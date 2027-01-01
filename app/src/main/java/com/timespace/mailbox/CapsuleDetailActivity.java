package com.timespace.mailbox;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputFilter;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.timespace.mailbox.databinding.ActivityCapsuleDetailBinding;
import com.timespace.mailbox.databinding.ItemReplyBinding;

import java.io.File;
import java.io.IOException;
import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.RequestBody;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/** Member B: PG-08 unwrap / detail / time dialogue, PRD v2.1.1. */
public final class CapsuleDetailActivity extends AppCompatActivity {

    public static final String EXTRA_CAPSULE_ID = "capsuleId";
    public static final String EXTRA_JUST_UNLOCKED = "justUnlocked";
    public static final String EXTRA_PREVIEW = "previewDetail";

    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private static final DateTimeFormatter SERVER_TIME = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss");

    private ActivityCapsuleDetailBinding binding;
    private DetailApi api;
    private ComposeApi composeApi;
    private SessionManager session;
    private SharedPreferences replyDrafts;
    private final ExecutorService images = Executors.newSingleThreadExecutor();
    private final ExecutorService cache = Executors.newSingleThreadExecutor();
    private final ReplyAdapter replyAdapter = new ReplyAdapter();

    private long capsuleId;
    private DetailApi.Detail detail;
    private boolean justUnlocked;
    private boolean animationPlayed;
    private boolean preview;
    private boolean offlineCache;
    private boolean sending;
    private boolean destroying;
    private Long compareFileId;
    private File compareFile;
    private Uri compareSource;
    private int imageGeneration;
    private Call<ApiResponse<DetailApi.Detail>> detailCall;
    private Call<ApiResponse<DetailApi.Reply>> replyCall;
    private Call<ApiResponse<JsonObject>> destroyCall;
    private Call<ApiResponse<JsonObject>> uploadCall;

    private final ActivityResultLauncher<PickVisualMediaRequest> pickCompare = registerForActivityResult(
            new ActivityResultContracts.PickVisualMedia(), uri -> {
                if (uri != null) prepareCompare(uri);
            });
    private final ActivityResultLauncher<Intent> compose = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK) load();
            });

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        binding = ActivityCapsuleDetailBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        capsuleId = getIntent().getLongExtra(EXTRA_CAPSULE_ID, 0);
        justUnlocked = getIntent().getBooleanExtra(EXTRA_JUST_UNLOCKED, false);
        preview = getIntent().getBooleanExtra(EXTRA_PREVIEW, false)
                || getIntent().getBooleanExtra("forcePreview", false);
        animationPlayed = state != null && state.getBoolean("animationPlayed", false);
        if (capsuleId <= 0) {
            toast("胶囊编号无效");
            finish();
            return;
        }

        session = SessionManager.get(this);
        api = RetrofitClient.get(this).create(DetailApi.class);
        composeApi = RetrofitClient.get(this).create(ComposeApi.class);
        replyDrafts = getSharedPreferences("reply_drafts", MODE_PRIVATE);

        binding.back.setOnClickListener(v -> finish());
        binding.retry.setOnClickListener(v -> load());
        binding.replyInput.setFilters(new InputFilter[]{replyLimit()});
        binding.pickCompare.setOnClickListener(v -> {
            if (readOnly()) return;
            pickCompare.launch(new PickVisualMediaRequest.Builder()
                    .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE).build());
        });
        binding.removeCompare.setOnClickListener(v -> clearCompare());
        binding.sendReply.setOnClickListener(v -> sendReply());
        binding.nextStage.setOnClickListener(v -> openNextStage());
        binding.destroy.setOnClickListener(v -> confirmDestroy());

        binding.replies.setLayoutManager(new LinearLayoutManager(this));
        binding.replies.setAdapter(replyAdapter);

        String saved = replyDrafts.getString(draftKey(), null);
        if (saved != null && !saved.trim().isEmpty()) {
            binding.replyInput.setText(saved);
            toast("已恢复上次未发送的回信");
        }
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() { finish(); }
        });

        if (preview) render(previewDetail());
        else load();
    }

    private InputFilter replyLimit() {
        return (source, start, end, dest, from, to) -> {
            int kept = dest.length() - (to - from);
            int available = Math.max(0, 1000 - kept);
            if (source.length() <= available) return null;
            if (available <= 0) return "";
            return source.subSequence(0, available);
        };
    }

    private String draftKey() {
        return session.serverUrl() + "_" + session.userId() + "_" + capsuleId;
    }

    private void load() {
        offlineCache = false;
        binding.loading.setVisibility(View.VISIBLE);
        binding.error.setVisibility(View.GONE);
        binding.sealedPanel.setVisibility(View.GONE);
        binding.openedPanel.setVisibility(View.GONE);
        if (detailCall != null) detailCall.cancel();
        detailCall = api.detail(capsuleId);
        detailCall.enqueue(new Callback<>() {
            @Override public void onResponse(Call<ApiResponse<DetailApi.Detail>> call,
                                             Response<ApiResponse<DetailApi.Detail>> response) {
                if (call.isCanceled()) return;
                ApiResponse<DetailApi.Detail> reply = response.body();
                if ((reply == null || reply.data == null) && response.errorBody() != null) {
                    try (var body = response.errorBody()) {
                        ApiResponse<?> error = new Gson().fromJson(body.string(), ApiResponse.class);
                        if (error != null && error.code == 4040) {
                            toast("胶囊已不存在或已销毁");
                            finish();
                            return;
                        }
                    } catch (IOException | RuntimeException ignored) {
                        // Fall through to the generic error state.
                    }
                }
                if (reply != null && reply.isSuccess() && reply.data != null) {
                    cacheDetail(reply.data);
                    render(reply.data);
                    return;
                }
                if (response.code() == 401 || (reply != null && reply.code == 4010)) return;
                binding.loading.setVisibility(View.GONE);
                binding.error.setVisibility(View.VISIBLE);
                binding.errorMessage.setText(reply == null
                        ? "读取失败（HTTP " + response.code() + "）"
                        : (reply.message == null ? "读取失败，请稍后重试" : reply.message));
            }

            @Override public void onFailure(Call<ApiResponse<DetailApi.Detail>> call, Throwable failure) {
                if (call.isCanceled()) return;
                boolean offline = failure instanceof ConnectException || failure instanceof SocketTimeoutException
                        || failure instanceof NoRouteToHostException || failure instanceof UnknownHostException;
                if (offline) {
                    handleOffline();
                    return;
                }
                binding.loading.setVisibility(View.GONE);
                binding.error.setVisibility(View.VISIBLE);
                binding.errorMessage.setText("读取失败，请检查服务日志或响应格式");
            }
        });
    }

    /** 断网降级：读取 C 的 Room 隔离缓存（serverUrl + userId），只读不写；无缓存时才回退本地示例预览。 */
    private void handleOffline() {
        String server = session.serverUrl();
        long userId = session.userId();
        cache.execute(() -> {
            CapsuleEntity entity = null;
            List<CapsuleReplyEntity> replyEntities = Collections.emptyList();
            try {
                if (userId != 0) {
                    entity = CapsuleCacheReader.loadCapsule(this, server, userId, capsuleId);
                    if (entity != null) {
                        List<CapsuleReplyEntity> loaded = CapsuleCacheReader.loadReplies(this, server, userId, capsuleId);
                        if (loaded != null) replyEntities = loaded;
                    }
                }
            } catch (RuntimeException ignored) {
                entity = null;
            }
            final CapsuleEntity cached = entity;
            final List<CapsuleReplyEntity> cachedReplies = replyEntities;
            runOnUiThread(() -> {
                if (isDestroyed() || isFinishing() || binding == null) return;
                if (cached != null) {
                    offlineCache = true;
                    justUnlocked = false;
                    render(fromCache(cached, cachedReplies));
                    toast("离线模式 · 已读取本地缓存，写操作已禁用");
                    return;
                }
                if (BuildConfig.DEBUG && SessionManager.EMULATOR_SERVER.equals(server)) {
                    preview = true;
                    render(previewDetail());
                    toast("本地预览模式 · 写操作已禁用");
                    return;
                }
                binding.loading.setVisibility(View.GONE);
                binding.error.setVisibility(View.VISIBLE);
                binding.errorMessage.setText("无法连接 " + server + "，且暂无本地缓存");
            });
        });
    }

    private static DetailApi.Detail fromCache(CapsuleEntity entity, List<CapsuleReplyEntity> rows) {
        DetailApi.Detail data = new DetailApi.Detail();
        data.id = entity.id;
        data.title = entity.title;
        data.moodTag = entity.moodTag;
        data.themeStyle = entity.themeStyle;
        data.unlockType = entity.unlockType;
        data.status = entity.status;
        data.canOpen = entity.canOpen;
        data.replyCount = entity.replyCount;
        data.unlockTime = entity.unlockTime;
        data.createdAt = entity.createdAt;
        List<DetailApi.Reply> replies = new ArrayList<>();
        if (entity.status == 1) {
            // 仅已开启胶囊允许读取正文与图片，严格防剧透
            data.content = entity.content;
            data.imageFileId = entity.imageFileId;
            for (CapsuleReplyEntity row : rows) {
                DetailApi.Reply reply = new DetailApi.Reply();
                reply.id = row.id;
                reply.replyContent = row.replyContent;
                reply.createdAt = row.createdAt;
                reply.compareImageFileId = row.compareImageFileId;
                replies.add(reply);
            }
        }
        data.replies = replies;
        return data;
    }

    /** 在线加载成功后同步详情与回信到 Room，供断网降级读取。 */
    private void cacheDetail(DetailApi.Detail data) {
        if (data == null || preview || offlineCache) return;
        String server = session.serverUrl();
        long userId = session.userId();
        if (userId == 0) return;
        List<CapsuleReplyEntity> replyEntities = new ArrayList<>();
        if (data.status == 1 && data.replies != null) {
            for (DetailApi.Reply r : data.replies) {
                replyEntities.add(CapsuleCacheWriter.fromReply(server, userId, capsuleId, r));
            }
        }
        CapsuleEntity entity = toCacheEntity(server, userId, data);
        cache.execute(() -> {
            try {
                CapsuleDao dao = AppDatabase.get(this).capsuleDao();
                dao.upsertCapsules(Collections.singletonList(entity));
                if (!replyEntities.isEmpty()) dao.upsertReplies(replyEntities);
            } catch (RuntimeException ignored) {
            }
        });
    }

    private void cacheReply(DetailApi.Reply created) {
        if (created == null || preview || offlineCache) return;
        String server = session.serverUrl();
        long userId = session.userId();
        if (userId == 0) return;
        CapsuleReplyEntity entity = CapsuleCacheWriter.fromReply(server, userId, capsuleId, created);
        cache.execute(() -> {
            try {
                AppDatabase.get(this).capsuleDao().upsertReplies(Collections.singletonList(entity));
            } catch (RuntimeException ignored) {
            }
        });
    }

    private static CapsuleEntity toCacheEntity(String server, long userId, DetailApi.Detail d) {
        CapsuleEntity e = new CapsuleEntity();
        e.serverUrl = server;
        e.userId = userId;
        e.id = d.id;
        e.title = d.title;
        e.moodTag = d.moodTag;
        e.themeStyle = d.themeStyle;
        e.createdAt = d.createdAt;
        e.replyCount = d.replyCount;
        e.status = d.status;
        e.canOpen = d.canOpen;
        e.unlockType = d.unlockType;
        e.unlockTime = (d.status == 0 && d.unlockType == 4) ? null : d.unlockTime;
        if (d.status == 1) {
            e.content = d.content;
            e.imageFileId = d.imageFileId;
        }
        e.syncedAt = System.currentTimeMillis();
        return e;
    }

    private void render(DetailApi.Detail data) {
        detail = data;
        MailSkin.show(binding.capsuleArt, data.themeStyle, false);
        MailSkin.show(binding.letterArt, data.themeStyle, true);
        binding.loading.setVisibility(View.GONE);
        binding.error.setVisibility(View.GONE);
        boolean opened = data.status == 1;
        binding.statusBadge.setText(opened ? "已开启 · 永久可读" : "封印中");
        binding.statusBadge.setTextColor(getColor(opened ? R.color.gold : R.color.aqua));
        binding.sealedPanel.setVisibility(opened ? View.GONE : View.VISIBLE);
        binding.openedPanel.setVisibility(opened ? View.VISIBLE : View.GONE);
        if (!opened) {
            renderSealed(data);
            return;
        }
        renderOpened(data);
        if (justUnlocked && !animationPlayed && ProfileStore.get(this).animationEnabled()) {
            animationPlayed = true;
            playUnwrapAnimation();
        }
    }

    private void renderSealed(DetailApi.Detail data) {
        binding.sealedTitle.setText(data.title);
        binding.sealedMood.setText(data.moodTag == null ? "期许" : data.moodTag);
        StringBuilder conditions = new StringBuilder();
        if (data.unlockType == 4) {
            conditions.append("时光盲盒 · 开启日由缘分决定\n");
        } else {
            if (data.unlockType == 1 || data.unlockType == 3) {
                conditions.append("开启时间：").append(friendlyTime(data.unlockTime)).append("\n");
                long seconds = remainingSeconds(data.unlockTime);
                if (seconds > 0) conditions.append(CapsuleAdapter.countdown(seconds)).append("\n");
            }
            if (data.unlockType == 2 || data.unlockType == 3) {
                conditions.append("目标地点：").append(data.locationName == null ? "已隐藏" : data.locationName).append("\n");
                if (data.locationAddress != null) conditions.append(data.locationAddress).append("\n");
            }
        }
        conditions.append("封存于 ").append(friendlyTime(data.createdAt));
        binding.sealedConditions.setText(conditions.toString());
    }

    private void renderOpened(DetailApi.Detail data) {
        binding.detailTitle.setText(data.title);
        String mood = data.moodTag == null ? "期许" : data.moodTag;
        String theme = MailSkin.label(data.themeStyle);
        binding.detailMeta.setText(mood + " · " + theme + "\n封存于 " + friendlyTime(data.createdAt)
                + "\n开启于 " + friendlyTime(data.unlockedAt));
        if (data.locationName != null) binding.detailMeta.append("\n" + data.locationName);
        if (data.locationAddress != null) binding.detailMeta.append("\n" + data.locationAddress);
        if (data.targetLat != null && data.targetLng != null) binding.detailMeta.append(String.format(java.util.Locale.ROOT, "\n%.6f, %.6f", data.targetLat, data.targetLng));
        binding.detailContent.setText(data.content == null ? "" : data.content);
        if (data.imageFileId != null) {
            binding.detailImage.setVisibility(View.VISIBLE);
            AuthGlideModule.file(this, data.imageFileId).into(binding.detailImage);
        } else {
            binding.detailImage.setVisibility(View.GONE);
        }
        replyAdapter.submit(data.replies);
        binding.replyEmpty.setVisibility(data.replies == null || data.replies.isEmpty() ? View.VISIBLE : View.GONE);
        applyWriteGuard();
    }

    private boolean readOnly() {
        return preview || offlineCache;
    }

    private void applyWriteGuard() {
        boolean writable = !readOnly();
        binding.replyBox.setVisibility(writable ? View.VISIBLE : View.GONE);
        binding.nextStage.setEnabled(writable);
        binding.destroy.setEnabled(writable);
        if (writable) binding.destroy.setTextColor(getColor(R.color.danger));
    }

    private AnimatorSet mailMotion;

    private ObjectAnimator move(View view, android.util.Property<View, Float> property,
                                float from, float to, long duration) {
        return ObjectAnimator.ofFloat(view, property, from, to).setDuration(duration);
    }

    private void playUnwrapAnimation() {
        playMailMotion(false, () -> {});
    }

    private void playMailMotion(boolean outgoing, Runnable finished) {
        View envelope = binding.envelope;
        View paper = binding.paper;
        View overlay = binding.unwrapOverlay;
        float rise = 80 * getResources().getDisplayMetrics().density;
        MailSkin.show(binding.envelope, detail.themeStyle, true);
        binding.motionLabel.setText(outgoing ? "回信已寄出" : "正在拆封");
        binding.motionLabel.setAlpha(outgoing ? 0f : 1f);
        envelope.setAlpha(1f);
        envelope.setTranslationY(0);
        envelope.setRotationX(0);
        paper.setScaleX(1f);
        paper.setScaleY(1f);
        paper.setAlpha(outgoing ? 1f : 0f);
        paper.setTranslationY(outgoing ? -rise : 0);
        overlay.setAlpha(outgoing ? 0f : 1f);
        overlay.setVisibility(View.VISIBLE);
        AnimatorSet motion = new AnimatorSet();
        if (outgoing) {
            Animator close = move(envelope, View.ROTATION_X, -24, 0, 180);
            envelope.setRotationX(-24);
            motion.playSequentially(move(overlay, View.ALPHA, 0, 1, 160),
                    move(paper, View.SCALE_Y, 1, .48f, 260),
                    move(paper, View.TRANSLATION_Y, -rise, 0, 330),
                    close);
            Animator fly = move(envelope, View.TRANSLATION_Y, 0, -rise, 460);
            motion.play(fly).after(close);
            motion.play(fly).with(move(envelope, View.ALPHA, 1, 0, 460))
                    .with(move(binding.motionLabel, View.ALPHA, 0, 1, 260))
                    .with(move(paper, View.ALPHA, 1, 0, 90));
            motion.play(move(overlay, View.ALPHA, 1, 0, 280)).after(fly);
        } else {
            Animator open = move(envelope, View.ROTATION_X, 0, -32, 240);
            Animator extract = move(paper, View.TRANSLATION_Y, 0, -rise, 500);
            motion.play(open).before(extract);
            motion.play(extract).with(move(paper, View.ALPHA, 0, 1, 220));
            Animator reveal = move(overlay, View.ALPHA, 1, 0, 390);
            motion.play(reveal).after(extract);
            motion.play(reveal).with(move(paper, View.SCALE_X, 1, 2, 390))
                    .with(move(paper, View.SCALE_Y, 1, 2, 390));
            binding.detailContent.setAlpha(0);
            binding.replyBox.setAlpha(0);
            Animator body = move(binding.detailContent, View.ALPHA, 0, 1, 280);
            motion.play(body).with(reveal);
            motion.play(move(binding.replyBox, View.ALPHA, 0, 1, 220)).after(body);
        }
        motion.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator());
        motion.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator animator) {
                overlay.setVisibility(View.GONE);
                mailMotion = null;
                finished.run();
            }
        });
        mailMotion = motion;
        overlay.postOnAnimation(() -> { if (mailMotion == motion) motion.start(); });
    }

    private void sendReply() {
        if (sending || readOnly()) return;
        String content = binding.replyInput.getText().toString().trim();
        if (content.isEmpty()) {
            binding.replyField.setError("请输入回信内容");
            return;
        }
        binding.replyField.setError(null);
        if (detail == null || detail.status != 1) {
            toast("只有已开启的胶囊才能回信");
            return;
        }

        JsonObject body = new JsonObject();
        String payload = session.serverUrl() + "|" + session.userId() + "|" + capsuleId + "|"
                + content + "|" + compareFileId;
        String requestId = UUID.nameUUIDFromBytes(payload.getBytes(StandardCharsets.UTF_8)).toString();
        body.addProperty("clientRequestId", requestId);
        body.addProperty("replyContent", content);
        if (compareFileId != null) body.addProperty("compareImageFileId", compareFileId);

        android.view.inputmethod.InputMethodManager keyboard =
                (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (keyboard != null) keyboard.hideSoftInputFromWindow(binding.replyInput.getWindowToken(), 0);
        binding.replyInput.clearFocus();
        sending = true;
        binding.sendReply.setEnabled(false);
        binding.sendReply.setText("发送中…");
        if (replyCall != null) replyCall.cancel();
        replyCall = api.reply(capsuleId, body);
        replyCall.enqueue(new Callback<>() {
            @Override public void onResponse(Call<ApiResponse<DetailApi.Reply>> call,
                                             Response<ApiResponse<DetailApi.Reply>> response) {
                if (call.isCanceled()) return;
                ApiResponse<DetailApi.Reply> reply = response.body();
                if (reply != null && reply.isSuccess() && reply.data != null) {
                    DetailApi.Reply created = reply.data;
                    List<DetailApi.Reply> list = detail.replies == null ? new ArrayList<>() : new ArrayList<>(detail.replies);
                    boolean duplicated = false;
                    for (DetailApi.Reply item : list) {
                        if (item.id == created.id) { duplicated = true; break; }
                    }
                    if (!duplicated) {
                        list.add(created);
                        detail.replyCount++;
                    }
                    Collections.sort(list, (a, b) -> {
                        String left = a.createdAt == null ? "" : a.createdAt;
                        String right = b.createdAt == null ? "" : b.createdAt;
                        return left.compareTo(right);
                    });
                    cacheReply(created);
                    replyAdapter.submit(list);
                    binding.replyEmpty.setVisibility(View.GONE);
                    binding.replyInput.setText(null);
                    replyDrafts.edit().remove(draftKey()).apply();
                    clearCompare();
                    setResult(RESULT_OK);
                    if (ProfileStore.get(CapsuleDetailActivity.this).animationEnabled()) {
                        playMailMotion(true, this::finishReply);
                    } else {
                        toast("回信已寄出");
                        finishReply();
                    }
                    return;
                }
                if (response.code() == 401 || (reply != null && reply.code == 4010)) {
                    replyDrafts.edit().putString(draftKey(), content).apply();
                    finishReply();
                    return;
                }
                toast(reply == null || reply.message == null ? "回信失败，请重试" : reply.message);
                finishReply();
            }

            @Override public void onFailure(Call<ApiResponse<DetailApi.Reply>> call, Throwable failure) {
                if (call.isCanceled()) return;
                replyDrafts.edit().putString(draftKey(), content).apply();
                toast("网络未连接，内容已暂存草稿");
                finishReply();
            }

            private void finishReply() {
                sending = false;
                binding.sendReply.setEnabled(true);
                binding.sendReply.setText("发送回信");
            }
        });
    }

    private void prepareCompare(Uri uri) {
        int generation = ++imageGeneration;
        compareSource = uri;
        if (uploadCall != null) uploadCall.cancel();
        compareFileId = null;
        binding.compareImage.setVisibility(View.VISIBLE);
        binding.removeCompare.setVisibility(View.VISIBLE);
        binding.compareImage.setImageURI(uri);
        images.execute(() -> {
            File output = null;
            try {
                output = File.createTempFile("compare-", ".jpg", photoDirectory());
                ComposePhoto.compress(getContentResolver(), uri, output);
                File ready = output;
                runOnUiThread(() -> {
                    if (generation != imageGeneration || isDestroyed() || isFinishing()) {
                        ready.delete();
                        return;
                    }
                    compareFile = ready;
                    uploadCompare();
                });
            } catch (IOException | RuntimeException error) {
                if (output != null) output.delete();
                runOnUiThread(() -> {
                    if (generation == imageGeneration) {
                        clearCompare();
                        toast("对比照处理失败，请重新选择");
                    }
                });
            }
        });
    }

    private File photoDirectory() throws IOException {
        File dir = new File(getCacheDir(), "reply_photos");
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("无法创建图片目录");
        return dir;
    }

    private void uploadCompare() {
        if (compareFile == null || readOnly()) return;
        RequestBody body = RequestBody.create(compareFile, MediaType.get("image/jpeg"));
        uploadCall = composeApi.upload(MultipartBody.Part.createFormData("file", "compare.jpg", body));
        uploadCall.enqueue(new Callback<>() {
            @Override public void onResponse(Call<ApiResponse<JsonObject>> call,
                                             Response<ApiResponse<JsonObject>> response) {
                if (call.isCanceled() || call != uploadCall) return;
                ApiResponse<JsonObject> reply = response.body();
                if (reply != null && reply.isSuccess() && reply.data != null
                        && reply.data.has("fileId") && reply.data.get("fileId").isJsonPrimitive()) {
                    compareFileId = reply.data.get("fileId").getAsLong();
                    toast("对比照已上传");
                } else {
                    clearCompare();
                    toast("对比照上传失败，请重新选择");
                }
            }

            @Override public void onFailure(Call<ApiResponse<JsonObject>> call, Throwable failure) {
                if (!call.isCanceled() && call == uploadCall) {
                    clearCompare();
                    toast("对比照上传失败，请重新选择");
                }
            }
        });
    }

    private void clearCompare() {
        ++imageGeneration;
        if (uploadCall != null) uploadCall.cancel();
        compareFileId = null;
        compareSource = null;
        if (compareFile != null) { compareFile.delete(); compareFile = null; }
        binding.compareImage.setImageURI(null);
        binding.compareImage.setVisibility(View.GONE);
        binding.removeCompare.setVisibility(View.GONE);
    }

    private void openNextStage() {
        if (readOnly() || detail == null) {
            toast("当前为只读模式，仅供查看");
            return;
        }
        Intent intent = new Intent(this, ComposeActivity.class)
                .putExtra(ComposeActivity.PARENT_ID, detail.id)
                .putExtra(ComposeActivity.PARENT_TITLE, detail.title);
        compose.launch(intent);
    }

    private void confirmDestroy() {
        if (readOnly() || detail == null || destroying) return;
        new MaterialAlertDialogBuilder(this)
                .setTitle("确认销毁这枚时空胶囊？")
                .setMessage("销毁后，原信、附件图片及所有回信记录将被永久清除且无法恢复。")
                .setNegativeButton("取消", null)
                .setPositiveButton("确认销毁", (dialog, which) -> destroy())
                .show();
    }

    private void destroy() {
        destroying = true;
        binding.destroy.setEnabled(false);
        if (destroyCall != null) destroyCall.cancel();
        destroyCall = api.destroy(capsuleId);
        destroyCall.enqueue(new Callback<>() {
            @Override public void onResponse(Call<ApiResponse<JsonObject>> call,
                                             Response<ApiResponse<JsonObject>> response) {
                if (call.isCanceled()) return;
                ApiResponse<JsonObject> reply = response.body();
                if (reply != null && (reply.isSuccess() || reply.code == 4040)) {
                    CapsuleCacheCleaner.clear(CapsuleDetailActivity.this, session.serverUrl(), session.userId(), capsuleId);
                    setResult(RESULT_OK);
                    toast("胶囊已销毁");
                    finish();
                    return;
                }
                toast(reply == null || reply.message == null ? "销毁失败，请重试" : reply.message);
                destroying = false;
                binding.destroy.setEnabled(true);
            }

            @Override public void onFailure(Call<ApiResponse<JsonObject>> call, Throwable failure) {
                if (call.isCanceled()) return;
                toast("销毁失败，请检查网络后重试");
                destroying = false;
                binding.destroy.setEnabled(true);
            }
        });
    }

    private static String friendlyTime(String value) {
        if (value == null || value.trim().isEmpty()) return "—";
        return value.trim();
    }

    private static long remainingSeconds(String value) {
        if (value == null) return 0;
        try {
            long deadline = LocalDateTime.parse(value.trim(), SERVER_TIME).atZone(ZONE).toInstant().toEpochMilli();
            return Math.max(0, (deadline - System.currentTimeMillis() + 999) / 1000);
        } catch (DateTimeParseException ignored) {
            return 0;
        }
    }

    private DetailApi.Detail previewDetail() {
        DetailApi.Detail data = new DetailApi.Detail();
        data.id = capsuleId;
        data.title = "写给毕业时的自己";
        data.moodTag = "期许";
        data.themeStyle = 1;
        data.unlockType = 1;
        data.status = 1;
        data.replyCount = 2;
        data.createdAt = "2026-06-01 10:00:00";
        data.unlockedAt = "2026-12-20 10:00:00";
        data.content = "希望你看到这封信的时候，依然记得今天为什么出发。\n"
                + "那些看起来很远的目标，其实都是一天一天走到的。\n"
                + "如果现在的生活和你想象的不一样，也请别急着否定自己——\n"
                + "你走过的每一步，都算数。";
        DetailApi.Reply first = new DetailApi.Reply();
        first.id = 1;
        first.replyContent = "今天终于拆开了这封信。毕业设计熬过的夜，现在想起来都是值得的。";
        first.createdAt = "2026-12-20 10:12:00";
        DetailApi.Reply second = new DetailApi.Reply();
        second.id = 2;
        second.replyContent = "下一次，想把“写给下一阶段的自己”这件事也坚持下来。";
        second.createdAt = "2026-12-21 09:30:00";
        data.replies = java.util.Arrays.asList(first, second);
        return data;
    }

    private void toast(String text) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putBoolean("animationPlayed", animationPlayed);
        String content = binding.replyInput.getText() == null ? "" : binding.replyInput.getText().toString().trim();
        if (!content.isEmpty()) replyDrafts.edit().putString(draftKey(), content).apply();
    }

    @Override protected void onDestroy() {
        ++imageGeneration;
        if (mailMotion != null) {
            mailMotion.removeAllListeners();
            mailMotion.cancel();
            mailMotion = null;
        }
        if (detailCall != null) detailCall.cancel();
        if (replyCall != null) replyCall.cancel();
        if (destroyCall != null) destroyCall.cancel();
        if (uploadCall != null) uploadCall.cancel();
        images.shutdownNow();
        cache.shutdownNow();
        if (compareFile != null) compareFile.delete();
        super.onDestroy();
    }

    private static final class ReplyAdapter extends RecyclerView.Adapter<ReplyAdapter.Holder> {
        private final List<DetailApi.Reply> items = new ArrayList<>();

        void submit(List<DetailApi.Reply> replies) {
            items.clear();
            if (replies != null) items.addAll(replies);
            notifyDataSetChanged();
        }

        @Override public Holder onCreateViewHolder(ViewGroup parent, int type) {
            return new Holder(ItemReplyBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
        }

        @Override public void onBindViewHolder(Holder holder, int position) {
            DetailApi.Reply reply = items.get(position);
            holder.view.content.setText(reply.replyContent == null ? "" : reply.replyContent);
            holder.view.meta.setText("回信 · " + (reply.createdAt == null ? "—" : reply.createdAt));
            if (reply.compareImageFileId != null) {
                holder.view.image.setVisibility(View.VISIBLE);
                AuthGlideModule.file(holder.itemView.getContext(), reply.compareImageFileId).into(holder.view.image);
            } else {
                holder.view.image.setVisibility(View.GONE);
            }
        }

        @Override public int getItemCount() { return items.size(); }

        static final class Holder extends RecyclerView.ViewHolder {
            final ItemReplyBinding view;
            Holder(ItemReplyBinding view) {
                super(view.getRoot());
                this.view = view;
            }
        }
    }
}
