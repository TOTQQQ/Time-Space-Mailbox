package com.timespace.mailbox;

import android.Manifest;
import android.app.NotificationManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.AbsoluteSizeSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.View;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import com.bumptech.glide.Glide;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.gson.JsonObject;
import com.timespace.mailbox.databinding.DialogLocationBinding;
import com.timespace.mailbox.databinding.FragmentProfileBinding;
import java.io.File;
import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/** 「我的」：个人资料、时光陪伴、个性化偏好、消息提醒、账号与安全、通用设置。 */
public final class ProfileFragment extends Fragment {
    private FragmentProfileBinding binding;
    private SessionManager session;
    private ProfileStore store;
    private ProfileApi profileApi;
    private AuthApi api;
    private final ExecutorService cacheWorker = Executors.newSingleThreadExecutor();
    private Call<ApiResponse<ProfileApi.Profile>> profileCall;
    private Call<ApiResponse<ProfileApi.Profile>> profileMutation;
    private Call<ApiResponse<JsonObject>> mutation;
    private Call<ApiResponse<AuthApi.DemoState>> stateCall;
    private Call<ApiResponse<CapsuleApi.Page>> listing;
    private boolean bindingSwitch, remindAsked;

    private final ActivityResultLauncher<String> notificationPermission = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), granted -> {
                if (binding == null) return;
                if (granted) {
                    persistRemind(true);
                } else {
                    binding.remindSwitch.setChecked(false);
                    notifyPermissionRefused();
                }
            });

    public ProfileFragment() { super(R.layout.fragment_profile); }

    @Override public void onViewCreated(View view, Bundle state) {
        binding = FragmentProfileBinding.bind(view);
        session = SessionManager.get(requireContext());
        store = ProfileStore.get(requireContext());
        profileApi = RetrofitClient.get(requireContext()).create(ProfileApi.class);
        api = RetrofitClient.get(requireContext()).create(AuthApi.class);

        renderLocal();
        bindActions();
        measureCache();
        loadProfile();
        binding.demoPanel.setVisibility(session.isDemoAccount() ? View.VISIBLE : View.GONE);
    }

    @Override public void onResume() {
        super.onResume();
        if (binding == null) return;
        renderLocal();
        if (session.isDemoAccount()) loadDemoState();
    }

    private void bindActions() {
        binding.editProfile.setOnClickListener(v -> editProfile());
        binding.accountId.setOnClickListener(v -> copyAccountId());
        binding.rowCapsuleSkin.setOnClickListener(v -> chooseSkin(true));
        binding.rowLetterSkin.setOnClickListener(v -> chooseSkin(false));
        binding.animationSwitch.setOnCheckedChangeListener((button, checked) -> {
            if (bindingSwitch) return;
            persistAnimation(checked);
        });
        binding.rowAnimation.setOnClickListener(v ->
                binding.animationSwitch.setChecked(!binding.animationSwitch.isChecked()));
        binding.remindSwitch.setOnCheckedChangeListener((button, checked) -> {
            if (bindingSwitch) return;
            if (!checked) {
                persistRemind(false);
                return;
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                    && ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS);
                return;
            }
            persistRemind(true);
        });
        binding.rowRemind.setOnClickListener(v ->
                binding.remindSwitch.setChecked(!binding.remindSwitch.isChecked()));
        binding.rowPassword.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), ChangePasswordActivity.class)));
        binding.rowCache.setOnClickListener(v -> confirmClearCache());
        binding.rowAbout.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), AboutActivity.class)));
        binding.logout.setOnClickListener(v -> confirmLogout());
        binding.demoDay1.setOnClickListener(v -> advanceTime(86400L));
        binding.demoDay7.setOnClickListener(v -> advanceTime(604800L));
        binding.demoDay30.setOnClickListener(v -> advanceTime(2592000L));
        binding.demoMock.setOnClickListener(v -> editMockLocation());
        binding.demoBlindbox.setOnClickListener(v -> pickBlindbox());
        binding.demoReset.setOnClickListener(v -> confirmReset());
    }

    // ------------------------------------------------------------------ 渲染

    /** 先用本地镜像渲染，避免首屏空白；联网后以服务端数据覆盖。 */
    private void renderLocal() {
        binding.nickname.setText(store.displayName());
        binding.accountId.setText("ID " + session.userId() + " · 点击复制");
        String signature = store.signature();
        binding.signature.setText(signature == null || signature.trim().isEmpty()
                ? "写一句话，介绍现在的自己" : signature.trim());
        renderAvatar(store.avatarFileId());
        renderCompanion(store.daysSinceJoin());
        renderSkins();
        bindingSwitch = true;
        binding.animationSwitch.setChecked(store.animationEnabled());
        binding.remindSwitch.setChecked(store.remindEnabled());
        bindingSwitch = false;
    }

    private void renderAvatar(long fileId) {
        if (fileId > 0) {
            AuthGlideModule.file(requireContext(), fileId)
                    .placeholder(R.drawable.ic_avatar_default)
                    .error(R.drawable.ic_avatar_default)
                    .circleCrop()
                    .into(binding.avatar);
        } else {
            binding.avatar.setImageResource(R.drawable.ic_avatar_default);
        }
    }

    private void renderCompanion(int days) {
        int day = Math.max(1, days);
        SpannableStringBuilder text = new SpannableStringBuilder("与时空信箱相遇的第 ");
        int start = text.length();
        text.append(String.valueOf(day));
        text.setSpan(new ForegroundColorSpan(requireContext().getColor(R.color.gold)), start, text.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        text.setSpan(new StyleSpan(android.graphics.Typeface.BOLD), start, text.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        text.setSpan(new AbsoluteSizeSpan(18, true), start, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        text.append(" 天");
        binding.companionTitle.setText(text);
    }

    private void renderSkins() {
        int capsuleStyle = store.capsuleSkin();
        int capsuleIndex = MailSkin.capsule(capsuleStyle);
        int letterIndex = MailSkin.letter(store.letterSkin());
        MailSkin.show(binding.capsuleSkinThumb, MailSkin.pair(capsuleIndex, capsuleIndex), false);
        binding.capsuleSkinName.setText(MailSkin.NAMES[capsuleIndex]);
        MailSkin.show(binding.letterSkinThumb, MailSkin.pair(capsuleIndex, letterIndex), true);
        binding.letterSkinName.setText(MailSkin.NAMES[letterIndex]);
    }

    // ------------------------------------------------------------------ 资料同步

    private void loadProfile() {
        if (profileCall != null) return;
        profileCall = profileApi.profile();
        profileCall.enqueue(new Callback<>() {
            @Override public void onResponse(Call<ApiResponse<ProfileApi.Profile>> call,
                                             Response<ApiResponse<ProfileApi.Profile>> response) {
                profileCall = null;
                if (binding == null) return;
                ApiResponse<ProfileApi.Profile> reply = response.body();
                if (reply != null && reply.isSuccess() && reply.data != null) {
                    store.save(reply.data);
                    renderLocal();
                }
            }

            @Override public void onFailure(Call<ApiResponse<ProfileApi.Profile>> call, Throwable failure) {
                profileCall = null;
                // 离线时保留本地镜像，用户仍可操作其余入口
            }
        });
    }

    private void patch(ProfileApi.Patch patch, String success) {
        if (profileMutation != null || mutation != null) {
            message("正在提交，请稍候");
            return;
        }
        profileMutation = profileApi.update(patch);
        profileMutation.enqueue(new Callback<>() {
            @Override public void onResponse(Call<ApiResponse<ProfileApi.Profile>> call,
                                             Response<ApiResponse<ProfileApi.Profile>> response) {
                profileMutation = null;
                if (binding == null) return;
                ApiResponse<ProfileApi.Profile> reply = response.body();
                if (reply != null && reply.isSuccess() && reply.data != null) {
                    store.save(reply.data);
                    renderLocal();
                    if (success != null) message(success);
                    return;
                }
                rollbackSwitches();
                message(reply != null && reply.message != null ? reply.message
                        : "保存失败（HTTP " + response.code() + "）");
            }

            @Override public void onFailure(Call<ApiResponse<ProfileApi.Profile>> call, Throwable failure) {
                profileMutation = null;
                if (binding == null) return;
                rollbackSwitches();
                message(offline(failure) ? "无法连接 " + session.serverUrl() + "，设置未保存"
                        : "保存失败，请稍后重试");
            }
        });
    }

    private void rollbackSwitches() {
        bindingSwitch = true;
        binding.animationSwitch.setChecked(store.animationEnabled());
        binding.remindSwitch.setChecked(store.remindEnabled());
        bindingSwitch = false;
    }

    private void persistAnimation(boolean enabled) {
        patch(ProfileApi.Patch.animation(enabled), enabled ? "已开启装饰动效" : "已关闭装饰动效");
    }

    private void persistRemind(boolean enabled) {
        patch(ProfileApi.Patch.remind(enabled), enabled ? "已开启到期提醒" : "已关闭到期提醒");
        if (enabled) ReadyCheckScheduler.schedule(requireContext());
    }

    private void notifyPermissionRefused() {
        if (remindAsked) return;
        remindAsked = true;
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("未获得通知权限")
                .setMessage("系统通知权限未开启，到期提醒无法送达。你可以稍后在系统设置中允许通知。")
                .setNegativeButton("暂不开启", null)
                .setPositiveButton("去设置", (dialog, which) -> openNotificationSettings())
                .show();
    }

    private void openNotificationSettings() {
        try {
            Intent intent = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, requireContext().getPackageName());
            startActivity(intent);
        } catch (RuntimeException ignored) {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                    .setData(Uri.parse("package:" + requireContext().getPackageName())));
        }
    }

    private void editProfile() {
        startActivity(new Intent(requireContext(), ProfileEditActivity.class));
    }

    private void copyAccountId() {
        android.content.ClipboardManager manager =
                (android.content.ClipboardManager) requireContext().getSystemService(Context.CLIPBOARD_SERVICE);
        manager.setPrimaryClip(android.content.ClipData.newPlainText("账号 ID", String.valueOf(session.userId())));
        message("账号 ID 已复制");
    }

    private void chooseSkin(boolean capsule) {
        int capsuleIndex = MailSkin.capsule(store.capsuleSkin());
        int letterIndex = MailSkin.letter(store.letterSkin());
        int selected = capsule ? capsuleIndex : letterIndex;
        new SkinPickerSheet(requireContext(), capsule, capsuleIndex, selected, index -> {
            if (capsule) {
                patch(ProfileApi.Patch.capsuleSkin(MailSkin.pair(index, index)), "默认胶囊皮肤已更新");
                binding.capsuleSkinThumb.setAlpha(1f);
                MailSkin.show(binding.capsuleSkinThumb, MailSkin.pair(index, index), false);
                binding.capsuleSkinName.setText(MailSkin.NAMES[index]);
            } else {
                patch(ProfileApi.Patch.letterSkin(MailSkin.pair(0, index)), "默认信封皮肤已更新");
                MailSkin.show(binding.letterSkinThumb, MailSkin.pair(capsuleIndex, index), true);
                binding.letterSkinName.setText(MailSkin.NAMES[index]);
            }
        }).show();
    }

    // ------------------------------------------------------------------ 缓存

    private void measureCache() {
        Context context = requireContext().getApplicationContext();
        cacheWorker.execute(() -> reportSize(size(context.getCacheDir())));
    }

    private void confirmClearCache() {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("清理缓存")
                .setMessage("将清理图片缓存、缩略图等可重新生成的临时文件；胶囊、信件、草稿、个人资料与登录状态都会保留。")
                .setNegativeButton("取消", null)
                .setPositiveButton("清理", (dialog, which) -> clearCache())
                .show();
    }

    private void clearCache() {
        Context context = requireContext().getApplicationContext();
        binding.cacheValue.setText("正在清理…");
        Glide.get(context).clearMemory();
        cacheWorker.execute(() -> {
            Glide.get(context).clearDiskCache();
            deleteChildren(context.getCacheDir());
            reportSize(size(context.getCacheDir()));
            if (binding != null) {
                binding.getRoot().post(() -> message("缓存已清理"));
            }
        });
    }

    private void reportSize(long bytes) {
        if (binding == null) return;
        binding.getRoot().post(() -> {
            if (binding == null) return;
            binding.cacheValue.setText(readable(bytes));
        });
    }

    private void confirmLogout() {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("退出登录")
                .setMessage("退出后需要重新输入用户名与密码。已封存的胶囊、信件与个人偏好在重新登录后仍然保留。")
                .setNegativeButton("取消", null)
                .setPositiveButton("退出", (dialog, which) -> {
                    session.logout();
                    startActivity(new Intent(requireContext(), LoginActivity.class)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
                    requireActivity().finish();
                })
                .show();
    }

    // ------------------------------------------------------------------ 演示沙盒

    private void loadDemoState() {
        if (stateCall != null) return;
        stateCall = api.demoState();
        stateCall.enqueue(new Callback<>() {
            @Override public void onResponse(Call<ApiResponse<AuthApi.DemoState>> call,
                                             Response<ApiResponse<AuthApi.DemoState>> response) {
                stateCall = null;
                if (binding == null) return;
                ApiResponse<AuthApi.DemoState> reply = response.body();
                if (reply != null && reply.isSuccess() && reply.data != null) {
                    renderDemoState(reply.data);
                    return;
                }
                binding.demoState.setText(reply != null && reply.message != null ? reply.message
                        : "演示状态读取失败（HTTP " + response.code() + "）");
            }

            @Override public void onFailure(Call<ApiResponse<AuthApi.DemoState>> call, Throwable failure) {
                stateCall = null;
                if (binding == null) return;
                binding.demoState.setText(offline(failure)
                        ? "无法连接 " + session.serverUrl() + "，演示面板暂不可用"
                        : "演示状态读取失败，请稍后重试");
            }
        });
    }

    private void renderDemoState(AuthApi.DemoState state) {
        StringBuilder text = new StringBuilder("演示时间：")
                .append(state.currentDemoTime == null ? "—" : state.currentDemoTime);
        long offset = state.timeOffsetSeconds;
        if (offset == 0) text.append("（未偏移）");
        else text.append(offset > 0 ? "（已快进 " + describe(offset) + "）"
                : "（已回拨 " + describe(-offset) + "）");
        if (state.mockLat != null && state.mockLng != null) {
            text.append(String.format(Locale.CHINA, "\n模拟坐标：%.5f, %.5f", state.mockLat, state.mockLng));
        } else {
            text.append("\n模拟坐标：未设置（使用客户端真实定位）");
        }
        binding.demoState.setText(text);
    }

    private void advanceTime(long seconds) {
        JsonObject body = new JsonObject();
        body.addProperty("addSeconds", seconds);
        mutate(api.advanceTime(body), "演示时间已快进 " + describe(seconds));
    }

    private void editMockLocation() {
        DialogLocationBinding dialog = DialogLocationBinding.inflate(getLayoutInflater());
        dialog.tip.setText("坐标使用高德 GCJ-02 坐标系；设置后服务端按该点判定地点胶囊。");
        AlertDialog alert = new MaterialAlertDialogBuilder(requireContext())
                .setTitle("设置模拟坐标")
                .setView(dialog.getRoot())
                .setNegativeButton("取消", null)
                .setPositiveButton("确定", null)
                .create();
        alert.setOnShowListener(ignored -> alert.getButton(DialogInterface.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    Double lat = number(text(dialog.lat));
                    Double lng = number(text(dialog.lng));
                    if (lat == null || lng == null || Math.abs(lat) > 90 || Math.abs(lng) > 180) {
                        dialog.latField.setError("请输入合法纬度（-90~90）");
                        dialog.lngField.setError("请输入合法经度（-180~180）");
                        return;
                    }
                    dialog.latField.setError(null);
                    dialog.lngField.setError(null);
                    alert.dismiss();
                    JsonObject body = new JsonObject();
                    body.addProperty("mockLat", lat);
                    body.addProperty("mockLng", lng);
                    mutate(api.setLocation(body), "模拟坐标已设置");
                }));
        alert.show();
    }

    private void pickBlindbox() {
        if (listing != null || mutation != null) {
            message("正在处理，请稍候");
            return;
        }
        listing = RetrofitClient.get(requireContext()).create(CapsuleApi.class)
                .list(CapsuleApi.Filter.ALL, null, null, null, null, null, 1, 50);
        listing.enqueue(new Callback<>() {
            @Override public void onResponse(Call<ApiResponse<CapsuleApi.Page>> call,
                                             Response<ApiResponse<CapsuleApi.Page>> response) {
                listing = null;
                if (binding == null) return;
                ApiResponse<CapsuleApi.Page> reply = response.body();
                if (reply == null || !reply.isSuccess() || reply.data == null
                        || reply.data.records == null) {
                    message(reply != null && reply.message != null ? reply.message : "胶囊列表读取失败");
                    return;
                }
                List<CapsuleApi.Summary> sealed = new ArrayList<>();
                for (CapsuleApi.Summary capsule : reply.data.records) {
                    if (capsule.status == 0 && capsule.unlockType == 4) sealed.add(capsule);
                }
                if (sealed.isEmpty()) {
                    message("当前没有封印中的随机盲盒");
                    return;
                }
                String[] labels = new String[sealed.size()];
                for (int i = 0; i < sealed.size(); i++) {
                    CapsuleApi.Summary capsule = sealed.get(i);
                    labels[i] = (capsule.title == null || capsule.title.isEmpty()
                            ? "未命名胶囊" : capsule.title) + "（ID " + capsule.id + "）";
                }
                new MaterialAlertDialogBuilder(requireContext())
                        .setTitle("选择要立即到期的盲盒")
                        .setItems(labels, (dialog, which) -> triggerBlindbox(sealed.get(which).id))
                        .setNegativeButton("取消", null)
                        .show();
            }

            @Override public void onFailure(Call<ApiResponse<CapsuleApi.Page>> call, Throwable failure) {
                listing = null;
                if (binding == null) return;
                message(offline(failure) ? "无法连接 " + session.serverUrl() + "，请确认服务已启动"
                        : "胶囊列表读取失败，请稍后重试");
            }
        });
    }

    private void triggerBlindbox(long capsuleId) {
        JsonObject body = new JsonObject();
        body.addProperty("capsuleId", capsuleId);
        mutate(api.triggerBlindbox(body), "盲盒已置为到期，可回胶囊舱拆封");
    }

    private void confirmReset() {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("重置演示数据？")
                .setMessage("将删除演示账号下的全部胶囊、回信与附件，并恢复 5 枚预置胶囊、清空时间偏移与模拟坐标。")
                .setNegativeButton("取消", null)
                .setPositiveButton("确认重置", (dialog, which) -> mutate(api.resetDemo(), "演示数据已重置"))
                .show();
    }

    private void mutate(Call<ApiResponse<JsonObject>> call, String success) {
        if (mutation != null) {
            message("正在处理，请稍候");
            return;
        }
        mutation = call;
        mutation.enqueue(new Callback<>() {
            @Override public void onResponse(Call<ApiResponse<JsonObject>> request,
                                             Response<ApiResponse<JsonObject>> response) {
                mutation = null;
                if (binding == null) return;
                ApiResponse<JsonObject> reply = response.body();
                if (reply != null && reply.isSuccess()) {
                    message(success);
                    loadDemoState();
                    return;
                }
                message(reply != null && reply.message != null ? reply.message
                        : "操作失败（HTTP " + response.code() + "）");
            }

            @Override public void onFailure(Call<ApiResponse<JsonObject>> request, Throwable failure) {
                mutation = null;
                if (binding == null) return;
                message(offline(failure) ? "无法连接 " + session.serverUrl() + "，请确认服务已启动"
                        : "操作失败，请稍后重试");
            }
        });
    }

    // ------------------------------------------------------------------ 工具方法

    private void message(String text) {
        if (binding != null) Toast.makeText(requireContext(), text, Toast.LENGTH_SHORT).show();
    }

    private static String text(android.widget.EditText field) {
        android.text.Editable value = field.getText();
        return value == null ? "" : value.toString().trim();
    }

    private static Double number(String value) {
        try {
            return Double.valueOf(value);
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private static String describe(long seconds) {
        long days = seconds / 86400;
        long hours = seconds % 86400 / 3600;
        long minutes = seconds % 3600 / 60;
        if (days > 0) return days + " 天" + (hours > 0 ? " " + hours + " 小时" : "");
        if (hours > 0) return hours + " 小时" + (minutes > 0 ? " " + minutes + " 分钟" : "");
        return Math.max(1, minutes) + " 分钟";
    }

    private static String readable(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format(Locale.CHINA, "%.0f KB", bytes / 1024.0);
        return String.format(Locale.CHINA, "%.1f MB", bytes / 1024.0 / 1024.0);
    }

    private static long size(File file) {
        if (file == null || !file.exists()) return 0;
        if (file.isFile()) return file.length();
        long total = 0;
        File[] children = file.listFiles();
        if (children != null) for (File child : children) total += size(child);
        return total;
    }

    private static void deleteChildren(File directory) {
        File[] children = directory == null ? null : directory.listFiles();
        if (children == null) return;
        for (File child : children) {
            if (child.isDirectory()) deleteChildren(child);
            child.delete();
        }
    }

    private static boolean offline(Throwable failure) {
        return failure instanceof ConnectException || failure instanceof SocketTimeoutException
                || failure instanceof NoRouteToHostException || failure instanceof UnknownHostException;
    }

    @Override public void onDestroyView() {
        if (profileCall != null) profileCall.cancel();
        if (profileMutation != null) profileMutation.cancel();
        if (mutation != null) mutation.cancel();
        if (stateCall != null) stateCall.cancel();
        if (listing != null) listing.cancel();
        profileCall = null;
        profileMutation = null;
        mutation = null;
        stateCall = null;
        listing = null;
        binding = null;
        super.onDestroyView();
    }

    @Override public void onDestroy() {
        cacheWorker.shutdown();
        super.onDestroy();
    }
}
