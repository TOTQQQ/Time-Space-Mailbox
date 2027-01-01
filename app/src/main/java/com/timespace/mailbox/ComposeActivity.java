package com.timespace.mailbox;

import android.Manifest;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputFilter;
import android.view.View;
import android.widget.Toast;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;
import com.bumptech.glide.Glide;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.timespace.mailbox.databinding.ActivityComposeBinding;
import java.io.File;
import java.io.IOException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.RequestBody;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public final class ComposeActivity extends AppCompatActivity {
    public static final String PARENT_ID = "parentCapsuleId";
    public static final String PARENT_TITLE = "parentTitle";
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss");
    private static final DateTimeFormatter HUMAN_TIME = DateTimeFormatter.ofPattern("uuuu年M月d日 HH:mm");
    private static final String[] RANGES = {"RANDOM_30_DAYS", "RANDOM_180_DAYS", "RANDOM_365_DAYS", "RANDOM_BIRTHDAY"};
    private static final String[] RANGE_LABELS = {"未来 30 天", "未来半年", "未来一年", "生日"};
    private static final String[] MOODS = {"期许", "快乐", "迷茫", "坚定", "秘密"};

    private final ExecutorService images = Executors.newSingleThreadExecutor();
    private ActivityComposeBinding ui;
    private ComposeDraftManager drafts;
    private ComposeDraftManager.Draft draft = new ComposeDraftManager.Draft();
    private ComposeApi api;
    private SessionManager session;
    private String server;
    private long user, parent;
    private int step = 1;
    private int imageGeneration;
    private boolean uploading, imageFailed, submitting, sealed, restoring, expanded;
    private File cameraFile, compressed;
    private Uri source;
    private Long fileId;
    private Call<ApiResponse<JsonObject>> uploadCall;
    private Call<ApiResponse<JsonElement>> sealCall;
    private HomeViewModel.Fix locationFix;

    private final ActivityResultLauncher<PickVisualMediaRequest> picker = registerForActivityResult(
            new ActivityResultContracts.PickVisualMedia(), uri -> { if (uri != null) prepareImage(uri); });
    private final ActivityResultLauncher<Uri> camera = registerForActivityResult(
            new ActivityResultContracts.TakePicture(), success -> {
                if (success && cameraFile != null) prepareImage(Uri.fromFile(cameraFile));
                else deleteCamera();
            });
    private final ActivityResultLauncher<String> permission = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) takePhoto();
                else toast("未授权相机，可从相册选图");
            });
    private final ActivityResultLauncher<Intent> map = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                Intent data = result.getData();
                if (result.getResultCode() != RESULT_OK || data == null) return;
                double lat = data.getDoubleExtra("targetLat", Double.NaN);
                double lng = data.getDoubleExtra("targetLng", Double.NaN);
                String name = data.getStringExtra("locationName");
                if (!(Math.abs(lat) <= 90 && Math.abs(lng) <= 180) || blank(name)) {
                    toast("请在地图上选定一个目标地点");
                    return;
                }
                draft.lat = lat;
                draft.lng = lng;
                draft.locationName = name;
                draft.locationAddress = data.getStringExtra(MapPickerActivity.EXTRA_ADDRESS);
                int selectedRadius = data.getIntExtra(MapPickerActivity.EXTRA_RADIUS, draft.radius);
                ui.radii.check(selectedRadius == 100 ? R.id.r100 : selectedRadius == 500 ? R.id.r500 : R.id.r300);
                render();
            });

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (SessionManager.get(this).token().trim().isEmpty()) {
            toast("请先登录，再写胶囊和上传配图");
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }
        ui = ActivityComposeBinding.inflate(getLayoutInflater());
        setContentView(ui.getRoot());
        session = SessionManager.get(this);
        server = session.serverUrl();
        user = session.userId();
        parent = getIntent().getLongExtra(PARENT_ID, 0);
        String parentTitle = getIntent().getStringExtra(PARENT_TITLE);
        ui.parent.setVisibility(parent > 0 ? View.VISIBLE : View.GONE);
        if (parent > 0) ui.parent.setText("承接自：《" + (parentTitle == null ? "上一阶段" : parentTitle) + "》");
        Intent intent = getIntent();
        if (intent.hasExtra("locationTime")) {
            locationFix = new HomeViewModel.Fix(intent.getDoubleExtra("currentLat", Double.NaN),
                    intent.getDoubleExtra("currentLng", Double.NaN), intent.getDoubleExtra("accuracy", Double.NaN),
                    intent.getLongExtra("locationTime", 0));
        }
        drafts = new ComposeDraftManager(this, server, user, parent);
        api = RetrofitClient.get(this).create(ComposeApi.class);
        ui.title.setFilters(new InputFilter[]{limit(ui.titleField, 30)});
        ui.body.setFilters(new InputFilter[]{limit(ui.bodyField, 5000)});
        ui.mood.setOnCheckedStateChangeListener((group, ids) ->
                show(ui.customMoodText, ids.contains(R.id.customMood)));
        ui.types.setOnCheckedChangeListener((group, id) -> {
            draft.type = id == R.id.place ? 2 : id == R.id.both ? 3 : id == R.id.blind ? 4 : 1;
            if (!restoring) render();
        });
        ui.radii.setOnCheckedChangeListener((group, id) -> draft.radius = id == R.id.r100 ? 100 : id == R.id.r500 ? 500 : 300);
        ui.ranges.setOnCheckedChangeListener((group, id) -> {
            draft.range = RANGES[id == R.id.d180 ? 1 : id == R.id.d365 ? 2 : id == R.id.birthday ? 3 : 0];
            if (!restoring && id == R.id.birthday && !birthdaySet()) {
                ui.ranges.check(R.id.d30);
                birthdayRequired();
            }
        });
        ui.capsuleCard.setOnClickListener(v -> chooseSkin(false));
        ui.letterCard.setOnClickListener(v -> chooseSkin(true));
        ui.back.setOnClickListener(v -> goBack());
        ui.memoryExpand.setOnClickListener(v -> {
            expanded = !expanded;
            render();
        });
        ui.map.setOnClickListener(v -> {
            try {
                Intent pickerIntent = new Intent(this, MapPickerActivity.class)
                        .putExtra(MapPickerActivity.EXTRA_RADIUS, draft.radius);
                if (draft.lat != null && draft.lng != null) {
                    pickerIntent.putExtra(MapPickerActivity.EXTRA_LAT, draft.lat.doubleValue());
                    pickerIntent.putExtra(MapPickerActivity.EXTRA_LNG, draft.lng.doubleValue());
                    pickerIntent.putExtra(MapPickerActivity.EXTRA_NAME, draft.locationName);
                }
                map.launch(pickerIntent);
            } catch (ActivityNotFoundException ignored) {
                toast("地图选点页面待接入");
            }
        });
        ui.pick.setOnClickListener(v -> picker.launch(new PickVisualMediaRequest.Builder()
                .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE).build()));
        ui.camera.setOnClickListener(v -> {
            if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) takePhoto();
            else permission.launch(Manifest.permission.CAMERA);
        });
        ui.remove.setOnClickListener(v -> clearImage());
        ui.retryImage.setOnClickListener(v -> {
            if (compressed != null) uploadImage();
            else if (source != null) prepareImage(source);
        });
        ui.next.setOnClickListener(v -> advance());
        ui.previous.setOnClickListener(v -> goBack());
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() { goBack(); }
        });
        if (state != null && state.getString("cameraName") != null) {
            cameraFile = new File(new File(getCacheDir(), "compose_photos"), state.getString("cameraName"));
        }
        if (state != null && state.getString("draft") != null) {
            draft = new Gson().fromJson(state.getString("draft"), ComposeDraftManager.Draft.class);
            step = state.getInt("step", 1);
            fileId = state.containsKey("fileId") ? state.getLong("fileId") : null;
        }
        ComposeDraftManager.Draft saved = state == null ? drafts.load() : null;
        if (saved != null && parent > 0) draft = saved;
        if (state == null) {
            // 新建胶囊时套用「我的」里设置的默认皮肤；创建过程中仍可临时更换。
            ProfileStore preferences = ProfileStore.get(this);
            draft.style = MailSkin.pair(MailSkin.capsule(preferences.capsuleSkin()),
                    MailSkin.letter(preferences.letterSkin()));
        }
        bindDraft();
        if (saved != null && parent == 0) {
            new MaterialAlertDialogBuilder(this).setTitle("检测到上次未封存的草稿，是否继续编辑？")
                    .setCancelable(false)
                    .setNegativeButton("新建空白", (dialog, which) -> drafts.clear())
                    .setPositiveButton("恢复草稿", (dialog, which) -> { draft = saved; bindDraft(); }).show();
        }
    }

    public void onLocationAvailable(HomeViewModel.Fix fix) { locationFix = fix; }

    private InputFilter limit(TextInputLayout field, int max) {
        return (source, start, end, dest, from, to) -> {
            int count = Character.codePointCount(dest, 0, from) + Character.codePointCount(dest, to, dest.length());
            int available = Math.max(0, max - count);
            boolean exceeded = Character.codePointCount(source, start, end) > available;
            field.post(() -> field.setError(exceeded ? "最多 " + max + " 字，超出部分已截断" : null));
            return exceeded ? source.subSequence(start, Character.offsetByCodePoints(source, start, available)) : null;
        };
    }

    private void bindDraft() {
        restoring = true;
        bindTime();
        ui.title.setText(draft.title);
        ui.body.setText(draft.content);
        int[] moods = {R.id.hope, R.id.joy, R.id.lost, R.id.firm, R.id.secret};
        int moodIndex = java.util.Arrays.asList(MOODS).indexOf(draft.mood);
        boolean custom = draft.customMood || moodIndex < 0;
        ui.customMoodText.setText(custom ? draft.mood : "");
        ui.mood.check(custom ? R.id.customMood : moods[moodIndex]);
        ui.types.check(new int[]{R.id.fixed, R.id.place, R.id.both, R.id.blind}[draft.type - 1]);
        ui.radii.check(draft.radius == 100 ? R.id.r100 : draft.radius == 500 ? R.id.r500 : R.id.r300);
        ui.ranges.check(new int[]{R.id.d30, R.id.d180, R.id.d365, R.id.birthday}[rangeIndex()]);
        restoring = false;
        render();
    }

    private void capture() {
        draft.title = ui.title.getText().toString();
        draft.content = ui.body.getText().toString();
        int mood = ui.mood.getCheckedChipId();
        draft.customMood = mood == R.id.customMood;
        draft.mood = draft.customMood ? ui.customMoodText.getText().toString().trim() : mood == R.id.joy ? MOODS[1] : mood == R.id.lost ? MOODS[2]
                                                   : mood == R.id.firm ? MOODS[3] : mood == R.id.secret ? MOODS[4] : MOODS[0];
    }

    private boolean timed() { return draft.type == 1 || draft.type == 3; }
    private boolean located() { return draft.type == 2 || draft.type == 3; }
    private int rangeIndex() { return Math.max(0, java.util.Arrays.asList(RANGES).indexOf(draft.range)); }
    private boolean birthdaySet() { return !blank(session.birthday()); }
    private static boolean blank(String text) {
        return text == null || text.codePoints().allMatch(code -> Character.isWhitespace(code) || Character.isSpaceChar(code));
    }

    private void chooseSkin(boolean envelope) {
        int capsule = MailSkin.capsule(draft.style);
        int letter = MailSkin.letter(draft.style);
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle(envelope ? "选择信封" : "选择胶囊")
                .setSingleChoiceItems(MailSkin.NAMES, envelope ? letter : capsule, (dialog, index) -> {
                    draft.style = envelope ? MailSkin.pair(capsule, index) : MailSkin.pair(index, letter);
                    render();
                    android.view.View art = envelope ? ui.letterArt : ui.capsuleArt;
                    art.setAlpha(0.55f);
                    art.animate().alpha(1f).setDuration(180).start();
                    dialog.dismiss();
                }).show();
    }

    private void render() {
        ui.capsuleName.setText(MailSkin.NAMES[MailSkin.capsule(draft.style)]);
        ui.letterName.setText(MailSkin.NAMES[MailSkin.letter(draft.style)]);
        MailSkin.show(ui.capsuleArt, draft.style, false);
        MailSkin.show(ui.letterArt, draft.style, true);
        ui.heading.setText(new String[]{"1 / 3  记录此刻", "2 / 3  约定重逢", "3 / 3  封存记忆"}[step - 1]);
        show(ui.heading, step != 3);
        show(ui.sealHeader, step == 3);
        show(ui.stepOne, step == 1);
        show(ui.stepTwo, step == 2);
        show(ui.stepThree, step == 3);
        show(ui.time, timed());
        show(ui.location, located());
        show(ui.ranges, draft.type == 4);
        ui.map.setText(draft.locationName == null ? "去地图选点" : "重新选点 · " + draft.locationName + (blank(draft.locationAddress) ? "" : "\n" + draft.locationAddress));
        boolean sealing = step == 3;
        ui.previous.setText(sealing ? "上一步" : "返回");
        ui.nextLabel.setText(submitting ? "正在封存…" : sealing ? "确认封存" : "下一步");
        setActionEnabled(!submitting && !uploading && !imageFailed);
        ui.previous.setEnabled(!submitting);
        ui.pick.setEnabled(!uploading);
        ui.camera.setEnabled(!uploading);
        show(ui.remove, source != null || fileId != null);
        show(ui.photo, source != null);
        show(ui.retryImage, imageFailed);
        show(ui.uploadStatus, uploading || fileId != null);
        ui.uploadStatus.setText(uploading ? "正在压缩并上传图片…" : "图片已上传");
        applyActionLayout(sealing);
        if (sealing) bindSealSummary();
    }

    /** 第三步「上一步：确认封存」按 3:7 分配，前两步保持等宽。 */
    private void applyActionLayout(boolean sealing) {
        android.widget.LinearLayout.LayoutParams left =
                (android.widget.LinearLayout.LayoutParams) ui.previous.getLayoutParams();
        android.widget.LinearLayout.LayoutParams right =
                (android.widget.LinearLayout.LayoutParams) ui.next.getLayoutParams();
        left.weight = sealing ? 0.3f : 1f;
        right.weight = sealing ? 0.7f : 1f;
        ui.previous.setLayoutParams(left);
        ui.next.setLayoutParams(right);
        show(ui.nextIcon, sealing);
    }

    private void setActionEnabled(boolean enabled) {
        ui.next.setEnabled(enabled);
        ui.next.setClickable(enabled);
        ui.next.setAlpha(enabled ? 1f : 0.55f);
    }

    /** 封存确认页：样式名称、记忆预览、开启条件。 */
    private void bindSealSummary() {
        ui.memoryTitle.setText(blank(draft.title) ? "未命名记忆" : draft.title.trim());
        ui.memoryMood.setText(blank(draft.mood) ? "心情" : draft.mood.trim());
        String content = draft.content == null ? "" : draft.content.trim();
        ui.memoryBody.setText(content.isEmpty() ? "（还没有写下正文）" : content);
        ui.memoryBody.setMaxLines(expanded ? Integer.MAX_VALUE : 9);
        ui.memoryBody.post(() -> {
            boolean truncated = ui.memoryBody.getLayout() != null
                    && ui.memoryBody.getLayout().getEllipsisCount(8) > 0;
            show(ui.memoryExpand, truncated || expanded);
            ui.memoryExpand.setText(expanded ? "收起" : "展开全文");
        });

        boolean blind = draft.type == 4;
        boolean showTime = blind || timed();
        boolean showPlace = located();
        show(ui.condTimeBlock, showTime);
        show(ui.condPlaceBlock, showPlace);
        show(ui.condDivider, showTime && showPlace);
        if (blind) ui.condTime.setText("时光盲盒 · " + RANGE_LABELS[rangeIndex()]);
        else ui.condTime.setText(HUMAN_TIME.format(Instant.ofEpochMilli(draft.time).atZone(ZONE)));
        if (showPlace) {
            ui.condPlace.setText(blank(draft.locationName) ? "未选择地点" : draft.locationName);
            ui.condRadius.setText(draft.radius + " 米以内");
        }
    }

    private static void show(View view, boolean visible) { view.setVisibility(visible ? View.VISIBLE : View.GONE); }
    private static String date(long time) { return TIME_FORMAT.format(Instant.ofEpochMilli(time).atZone(ZONE)); }

    private void bindTime() {
        ZonedDateTime selected = draft.time == 0 ? ZonedDateTime.now(ZONE).plusDays(1)
                : Instant.ofEpochMilli(draft.time).atZone(ZONE);
        int thisYear = ZonedDateTime.now(ZONE).getYear();
        ui.pickYear.setMinValue(thisYear);
        ui.pickYear.setMaxValue(thisYear + 50);
        ui.pickYear.setWrapSelectorWheel(false);
        ui.pickMonth.setMinValue(1);
        ui.pickMonth.setMaxValue(12);
        ui.pickMonth.setWrapSelectorWheel(true);
        ui.pickYear.setValue(selected.getYear());
        ui.pickMonth.setValue(selected.getMonthValue());
        ui.pickYear.setOnValueChangedListener((picker, oldValue, newValue) -> refreshDays(0));
        ui.pickMonth.setOnValueChangedListener((picker, oldValue, newValue) -> refreshDays(0));
        ui.pickDay.setOnValueChangedListener((picker, oldValue, newValue) -> readTime());
        ui.openClock.setIs24HourView(true);
        ui.openClock.setHour(selected.getHour());
        ui.openClock.setMinute(selected.getMinute());
        ui.openClock.setOnTimeChangedListener((picker, hour, minute) -> readTime());
        refreshDays(selected.getDayOfMonth());
    }

    private void refreshDays(int preferDay) {
        int max = java.time.YearMonth.of(ui.pickYear.getValue(), ui.pickMonth.getValue()).lengthOfMonth();
        int day = preferDay > 0 ? preferDay : ui.pickDay.getValue();
        ui.pickDay.setMinValue(1);
        ui.pickDay.setMaxValue(max);
        ui.pickDay.setWrapSelectorWheel(false);
        ui.pickDay.setValue(Math.min(Math.max(1, day), max));
        readTime();
    }

    private void readTime() {
        int day = ui.pickDay.getValue();
        if (day < 1) return;
        draft.time = LocalDateTime.of(ui.pickYear.getValue(), ui.pickMonth.getValue(), day,
                ui.openClock.getHour(), ui.openClock.getMinute())
                .atZone(ZONE).toInstant().toEpochMilli();
    }

    private void birthdayRequired() {
        new MaterialAlertDialogBuilder(this).setTitle("请先设置生日")
                .setMessage("生日盲盒需要生日信息，请先到个人中心设置生日。")
                .setNegativeButton("取消", null)
                .setPositiveButton("去个人中心", (dialog, which) -> {
                    capture();
                    if (hasContent()) drafts.save(draft);
                    startActivity(new Intent(this, MainActivity.class)
                            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                            .putExtra("openProfile", true));
                    finish();
                }).show();
    }

    private boolean validateConditions() {
        if (timed() && draft.time < System.currentTimeMillis() + 300_000) {
            toast("请选择至少 5 分钟后的时间");
            return false;
        }
        if (located() && (draft.lat == null || draft.lng == null)) {
            toast("请在地图上选定一个目标地点");
            return false;
        }
        if (draft.type == 4 && rangeIndex() == 3 && !birthdaySet()) {
            birthdayRequired();
            return false;
        }
        return true;
    }

    private void advance() {
        capture();
        if (step == 1) {
            if (blank(draft.title)) ui.titleField.setError("请填写胶囊标题（1–30 字）");
            if (blank(draft.content)) ui.bodyField.setError("请写下想对未来说的话");
            if (draft.customMood && blank(draft.mood)) {
                ui.customMoodText.setError("请输入自定义心情");
                ui.customMoodText.requestFocus();
                return;
            }
            if (blank(draft.title) || blank(draft.content)) return;
        } else if (!validateConditions()) {
            if (step == 3) changeStep(2);
            return;
        }
        if (step < 3) changeStep(step + 1);
        else new MaterialAlertDialogBuilder(this).setTitle("确认封存这段记忆？")
                .setMessage("封存后，你将无法修改信件内容和开启条件。在指定条件满足之前，也无法查看信件内容。")
                .setNegativeButton("继续编辑", null)
                .setPositiveButton("确认封存", (dialog, which) -> seal()).show();
    }

    private void changeStep(int value) {
        step = value;
        render();
        ui.scroll.scrollTo(0, 0);
    }

    private boolean hasContent() {
        return draft.customMood || !blank(draft.title) || !blank(draft.content) || source != null || fileId != null;
    }

    private void goBack() {
        if (submitting) return;
        if (step > 1) { changeStep(step - 1); return; }
        capture();
        if (!hasContent()) { finish(); return; }
        new MaterialAlertDialogBuilder(this).setTitle("保存草稿？")
                .setMessage("草稿保留文字和开启条件，配图需要重新选择。")
                .setNegativeButton("不保存", (dialog, which) -> { drafts.clear(); finish(); })
                .setNeutralButton("继续编辑", null)
                .setPositiveButton("保存草稿", (dialog, which) -> { drafts.save(draft); finish(); }).show();
    }

    private void takePhoto() {
        deleteCamera();
        try {
            cameraFile = File.createTempFile("camera-", ".jpg", photoDirectory());
            camera.launch(FileProvider.getUriForFile(this, getPackageName() + ".compose.files", cameraFile));
        } catch (IOException | ActivityNotFoundException | SecurityException error) {
            deleteCamera();
            toast("无法打开相机");
        }
    }

    private File photoDirectory() throws IOException {
        File dir = new File(getCacheDir(), "compose_photos");
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("无法创建图片目录");
        return dir;
    }

    private void prepareImage(Uri uri) {
        int generation = ++imageGeneration;
        if (uploadCall != null) uploadCall.cancel();
        deleteCompressed();
        fileId = null;
        source = uri;
        uploading = true;
        imageFailed = false;
        Glide.with(this).load(uri).into(ui.photo);
        render();
        images.execute(() -> {
            File output = null;
            try {
                output = File.createTempFile("upload-", ".jpg", photoDirectory());
                ComposePhoto.compress(getContentResolver(), uri, output);
                File ready = output;
                runOnUiThread(() -> {
                    if (generation != imageGeneration || isDestroyed() || isFinishing()) {
                        ready.delete();
                        return;
                    }
                    compressed = ready;
                    if (cameraFile != null && Uri.fromFile(cameraFile).equals(uri)) {
                        Glide.with(this).load(ready).into(ui.photo);
                        deleteCamera();
                    }
                    uploadImage();
                });
            } catch (IOException | RuntimeException error) {
                if (output != null) output.delete();
                runOnUiThread(() -> {
                    if (generation == imageGeneration && !isDestroyed() && !isFinishing()) imageError();
                });
            }
        });
    }

    private boolean sameSession() { return server.equals(session.serverUrl()) && user == session.userId(); }

    private void uploadImage() {
        if (!sameSession()) { imageError(); toast("会话已变更，请重新进入写信"); return; }
        uploading = true;
        imageFailed = false;
        render();
        RequestBody body = RequestBody.create(compressed, MediaType.get("image/jpeg"));
        uploadCall = api.upload(MultipartBody.Part.createFormData("file", "capsule.jpg", body));
        uploadCall.enqueue(new Callback<>() {
            @Override public void onResponse(Call<ApiResponse<JsonObject>> call, Response<ApiResponse<JsonObject>> response) {
                if (call.isCanceled() || call != uploadCall || isFinishing()) return;
                ApiResponse<JsonObject> reply = response.body();
                if (reply == null || !reply.isSuccess() || reply.data == null || !reply.data.has("fileId")
                        || !reply.data.get("fileId").isJsonPrimitive()) {
                    imageError();
                    toast(reply != null && reply.message != null ? reply.message : "上传失败（HTTP " + response.code() + "）");
                    return;
                }
                fileId = reply.data.get("fileId").getAsLong();
                uploading = false;
                render();
            }
            @Override public void onFailure(Call<ApiResponse<JsonObject>> call, Throwable failure) {
                if (!call.isCanceled() && call == uploadCall && !isFinishing()) {
                    imageError();
                    toast("无法连接服务器，请检查网络后重试");
                }
            }
        });
    }

    private void imageError() { uploading = false; imageFailed = true; render(); }

    private void clearImage() {
        ++imageGeneration;
        if (uploadCall != null) uploadCall.cancel();
        Glide.with(this).clear(ui.photo);
        uploading = false;
        imageFailed = false;
        source = null;
        fileId = null;
        deleteCompressed();
        deleteCamera();
        render();
    }

    private void deleteCompressed() { if (compressed != null) { compressed.delete(); compressed = null; } }
    private void deleteCamera() { if (cameraFile != null) { cameraFile.delete(); cameraFile = null; } }

    private LocationHelper sealLocator;
    private final ActivityResultLauncher<String[]> sealPermissions = registerForActivityResult(
            new ActivityResultContracts.RequestMultiplePermissions(), grants -> {
                if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                    locateForSeal();
                } else {
                    locationFailed("请在系统设置中允许时空信箱使用精确位置，再重试封存。");
                }
            });

    private void locationFailed(String reason) {
        submitting = false;
        render();
        new MaterialAlertDialogBuilder(this).setTitle("未能获取封存位置").setMessage(reason)
                .setNegativeButton("继续编辑", null)
                .setPositiveButton("重试封存", (dialog, which) -> seal()).show();
    }

    private void locateForSeal() {
        if (sealLocator != null) sealLocator.destroy();
        sealLocator = new LocationHelper(this);
        toast("正在定位，最多等待 30 秒");
        sealLocator.requestForSeal(new LocationHelper.Callback() {
            public void onSuccess(LocationPayload p) {
                if (isFinishing() || isDestroyed()) return;
                locationFix = new HomeViewModel.Fix(p.currentLat, p.currentLng, p.accuracy, p.locationTime);
                if (!locationFix.valid()) { locationFailed("定位已过期，请重新获取当前位置。"); return; }
                submitting = false;
                seal();
            }
            public void onFail(String reason) {
                if (!isFinishing() && !isDestroyed()) locationFailed(reason);
            }
        });
    }

    private void seal() {
        if (submitting || sealed || uploading || imageFailed || !validateConditions()) return;
        if (!sameSession()) { toast("会话已变更，请重新进入写信"); return; }
        if (located() && (locationFix == null || !locationFix.valid())) {
            submitting = true;
            render();
            if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                locateForSeal();
            } else {
                sealPermissions.launch(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION,
                        Manifest.permission.ACCESS_FINE_LOCATION});
            }
            return;
        }
        JsonObject request = new JsonObject();
        if (parent > 0) request.addProperty(PARENT_ID, parent);
        request.addProperty("title", draft.title.trim());
        request.addProperty("content", draft.content);
        request.addProperty("moodTag", draft.mood);
        request.addProperty("themeStyle", draft.style);
        request.addProperty("unlockType", draft.type);
        if (fileId != null) request.addProperty("imageFileId", fileId);
        if (timed()) request.addProperty("unlockTime", date(draft.time));
        if (located()) {
            request.addProperty("targetLat", draft.lat);
            request.addProperty("targetLng", draft.lng);
            request.addProperty("locationName", draft.locationName);
            request.addProperty("locationAddress", draft.locationAddress);
            request.addProperty("unlockRadius", draft.radius);
        }
        if (draft.type == 4) request.addProperty("randomRangeType", draft.range);
        String payload = UUID.nameUUIDFromBytes(request.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
        if (!payload.equals(draft.requestPayload) || draft.requestId == null) {
            draft.requestPayload = payload;
            draft.requestId = UUID.randomUUID().toString();
        }
        request.addProperty("clientRequestId", draft.requestId);
        if (locationFix != null && (located() || locationFix.valid())) {
            request.addProperty("currentLat", locationFix.lat);
            request.addProperty("currentLng", locationFix.lng);
            request.addProperty("accuracy", locationFix.accuracy);
            request.addProperty("locationTime", locationFix.time);
            request.addProperty("coordinateType", "GCJ02");
        }
        drafts.save(draft);
        submitting = true;
        render();
        sealCall = api.seal(request);
        sealCall.enqueue(new Callback<>() {
            @Override public void onResponse(Call<ApiResponse<JsonElement>> call, Response<ApiResponse<JsonElement>> response) {
                if (call.isCanceled() || isFinishing()) return;
                ApiResponse<JsonElement> reply = response.body();
                android.util.Log.w("Compose", "seal http=" + response.code()
                        + " reply=" + (reply == null ? "null" : (reply.code + " " + reply.message)));
                if (reply != null && reply.isSuccess()) {
                    sealed = true;
                    drafts.clear();
                    clearImage();
                    setResult(RESULT_OK);
                    JsonElement left = null;
                    if (reply.data != null && reply.data.isJsonObject()) {
                        left = reply.data.getAsJsonObject().get("hasLeftSinceCreate");
                    }
                    boolean inside = located() && left != null && left.isJsonPrimitive()
                            && ("false".equals(left.getAsString()) || "0".equals(left.getAsString()));
                    if (inside) {
                        new MaterialAlertDialogBuilder(ComposeActivity.this).setTitle("封存成功")
                                .setMessage("封存成功！你当前正处于目标地点范围内，请后续在范围外打开一次本应用，再次回到此处即可激活开启资格")
                                .setPositiveButton("知道了", (dialog, which) -> finish())
                                .setOnCancelListener(dialog -> finish()).show();
                    } else {
                        toast("封存成功");
                        if (ProfileStore.get(ComposeActivity.this).animationEnabled()) {
                            ui.capsuleArt.animate().scaleX(0.90f).scaleY(0.90f)
                                    .alpha(0.6f).setDuration(180).withEndAction(ComposeActivity.this::finish).start();
                        } else {
                            finish();
                        }
                    }
                } else failed(reply == null ? null : reply.message);
            }
            @Override public void onFailure(Call<ApiResponse<JsonElement>> call, Throwable failure) {
                android.util.Log.w("Compose", "seal failure: " + failure);
                if (!call.isCanceled() && !isFinishing()) failed(null);
            }
        });
    }

    private void failed(String error) {
        submitting = false;
        render();
        toast(error == null ? "封存失败，请检查网络后重试" : error);
    }

    private void toast(String text) { Toast.makeText(this, text, Toast.LENGTH_SHORT).show(); }

    @Override protected void onSaveInstanceState(Bundle state) {
        capture();
        state.putString("draft", new Gson().toJson(draft));
        state.putInt("step", step);
        if (cameraFile != null) state.putString("cameraName", cameraFile.getName());
        if (fileId != null) state.putLong("fileId", fileId);
        super.onSaveInstanceState(state);
    }

    @Override protected void onDestroy() {
        if (sealLocator != null) sealLocator.destroy();
        ++imageGeneration;
        if (uploadCall != null) uploadCall.cancel();
        if (sealCall != null) sealCall.cancel();
        images.shutdownNow();
        deleteCompressed();
        if (isFinishing()) deleteCamera();
        super.onDestroy();
    }
}