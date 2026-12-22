package com.timespace.mailbox;

import android.app.DatePickerDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import com.bumptech.glide.Glide;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.gson.JsonObject;
import com.timespace.mailbox.databinding.DialogLocationBinding;
import com.timespace.mailbox.databinding.DialogServerBinding;
import com.timespace.mailbox.databinding.FragmentProfileBinding;
import java.io.File;
import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/** 成员 E：我的页面（生日设置、服务器地址、缓存清理、演示沙盒面板、退出登录）。 */
public final class ProfileFragment extends Fragment {
    private FragmentProfileBinding binding;
    private SessionManager session;
    private AuthApi api;
    private final ExecutorService cacheWorker = Executors.newSingleThreadExecutor();
    private Call<ApiResponse<JsonObject>> mutation;
    private Call<ApiResponse<AuthApi.DemoState>> stateCall;
    private Call<ApiResponse<CapsuleApi.Page>> listing;

    public ProfileFragment() { super(R.layout.fragment_profile); }

    @Override public void onViewCreated(View view, Bundle state) {
        binding = FragmentProfileBinding.bind(view);
        session = SessionManager.get(requireContext());
        api = RetrofitClient.get(requireContext()).create(AuthApi.class);
        renderAccount();
        renderBirthday();
        binding.serverValue.setText(session.serverUrl());
        binding.birthdayBtn.setOnClickListener(v -> pickBirthday());
        binding.serverBtn.setOnClickListener(v -> editServer());
        binding.cacheClear.setOnClickListener(v -> clearCache());
        binding.logout.setOnClickListener(v -> confirmLogout());
        binding.demoPanel.setVisibility(session.isDemoAccount() ? View.VISIBLE : View.GONE);
        binding.demoDay1.setOnClickListener(v -> advanceTime(86400L));
        binding.demoDay7.setOnClickListener(v -> advanceTime(604800L));
        binding.demoDay30.setOnClickListener(v -> advanceTime(2592000L));
        binding.demoMock.setOnClickListener(v -> editMockLocation());
        binding.demoBlindbox.setOnClickListener(v -> pickBlindbox());
        binding.demoReset.setOnClickListener(v -> confirmReset());
        measureCache();
    }

    @Override public void onResume() {
        super.onResume();
        if (binding != null && session.isDemoAccount()) loadDemoState();
    }

    // ------------------------------------------------------------------ 账号与生日

    private void renderAccount() {
        binding.accountName.setText(session.username().isEmpty() ? "未登录" : session.username());
        binding.accountType.setText(session.isDemoAccount()
                ? "演示账号 · 可模拟时间快进与地点抵达" : "普通账号");
    }

    private void renderBirthday() {
        String birthday = session.birthday();
        boolean empty = birthday == null || birthday.isEmpty();
        binding.accountBirthday.setText(empty ? "生日：未设置（生日盲盒需先设置）" : "生日：" + birthday);
        binding.birthdayBtn.setText(empty ? "设置生日" : "修改生日");
    }

    private void pickBirthday() {
        LocalDate start = parseBirthday();
        if (start == null) start = LocalDate.now().minusYears(20);
        DatePickerDialog dialog = new DatePickerDialog(requireContext(),
                (picker, year, month, day) -> saveBirthday(LocalDate.of(year, month + 1, day)),
                start.getYear(), start.getMonthValue() - 1, start.getDayOfMonth());
        dialog.getDatePicker().setMaxDate(System.currentTimeMillis());
        dialog.show();
    }

    private LocalDate parseBirthday() {
        String birthday = session.birthday();
        if (birthday == null || birthday.isEmpty()) return null;
        try {
            return LocalDate.parse(birthday);
        } catch (DateTimeParseException ignored) {
            return null;
        }
    }

    private void saveBirthday(LocalDate value) {
        if (mutation != null) {
            message("正在提交，请稍候");
            return;
        }
        String text = value.toString();
        binding.birthdayBtn.setEnabled(false);
        mutation = api.birthday(new AuthApi.Birthday(text));
        mutation.enqueue(new Callback<>() {
            @Override public void onResponse(Call<ApiResponse<JsonObject>> call,
                                             Response<ApiResponse<JsonObject>> response) {
                mutation = null;
                if (binding == null) return;
                binding.birthdayBtn.setEnabled(true);
                ApiResponse<JsonObject> reply = response.body();
                if (reply != null && reply.isSuccess()) {
                    session.setBirthday(text);
                    renderBirthday();
                    message("生日已保存");
                    return;
                }
                message(reply != null && reply.message != null ? reply.message
                        : "生日保存失败（HTTP " + response.code() + "）");
            }

            @Override public void onFailure(Call<ApiResponse<JsonObject>> call, Throwable failure) {
                mutation = null;
                if (binding == null) return;
                binding.birthdayBtn.setEnabled(true);
                message(offline(failure) ? "无法连接 " + session.serverUrl() + "，请确认服务已启动"
                        : "生日保存失败，请稍后重试");
            }
        });
    }

    // ------------------------------------------------------------------ 服务器与缓存

    private void editServer() {
        DialogServerBinding dialog = DialogServerBinding.inflate(getLayoutInflater());
        dialog.serverInput.setText(session.serverUrl());
        AlertDialog alert = new MaterialAlertDialogBuilder(requireContext())
                .setTitle("修改服务器地址")
                .setMessage("切换服务器会清除当前登录状态，需要重新登录。")
                .setView(dialog.getRoot())
                .setNegativeButton("取消", null)
                .setPositiveButton("保存", null)
                .create();
        alert.setOnShowListener(ignored -> alert.getButton(DialogInterface.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    try {
                        session.setServerUrl(text(dialog.serverInput));
                    } catch (RuntimeException invalid) {
                        dialog.serverField.setError("请输入形如 http://192.168.1.10:8080/ 的根地址");
                        return;
                    }
                    alert.dismiss();
                    session.logout();
                    Intent intent = new Intent(requireContext(), LoginActivity.class)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    startActivity(intent);
                    requireActivity().finish();
                }));
        alert.show();
    }

    private void measureCache() {
        Context context = requireContext().getApplicationContext();
        cacheWorker.execute(() -> reportSize(size(context.getCacheDir())));
    }

    private void clearCache() {
        Context context = requireContext().getApplicationContext();
        binding.cacheClear.setEnabled(false);
        binding.cacheValue.setText("正在清理…");
        Glide.get(context).clearMemory();
        cacheWorker.execute(() -> {
            Glide.get(context).clearDiskCache();
            deleteChildren(context.getCacheDir());
            reportSize(size(context.getCacheDir()));
        });
    }

    private void reportSize(long bytes) {
        if (binding == null) return;
        binding.getRoot().post(() -> {
            if (binding == null) return;
            binding.cacheClear.setEnabled(true);
            binding.cacheValue.setText(readable(bytes));
        });
    }

    private void confirmLogout() {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("退出登录")
                .setMessage("退出后需要重新输入用户名与密码。")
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
        if (mutation != null) mutation.cancel();
        if (stateCall != null) stateCall.cancel();
        if (listing != null) listing.cancel();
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
