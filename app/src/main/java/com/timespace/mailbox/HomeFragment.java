package com.timespace.mailbox;

import android.Manifest;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.gson.JsonObject;
import com.timespace.mailbox.databinding.FragmentHomeBinding;

import java.util.Collections;

public final class HomeFragment extends Fragment implements CapsuleAdapter.Listener {
    private static final int REQ_LOCATION = 1001;

    private FragmentHomeBinding binding;
    private HomeViewModel model;
    private CapsuleAdapter adapter;
    private LocationHelper locationHelper;
    private boolean locationRequested;

    private final ActivityResultLauncher<Intent> detail = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                if (model != null) model.refresh(model.filter);
            });
    private final ActivityResultLauncher<Intent> compose = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == android.app.Activity.RESULT_OK && model != null)
                    model.refresh(model.filter);
            });
    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            adapter.tick();
            binding.capsules.postDelayed(this, 1000);
        }
    };

    public HomeFragment() { super(R.layout.fragment_home); }

    /** Member C supplies GCJ02 fixes on the main thread while this view is active. */
    public void onLocationAvailable(HomeViewModel.Fix fix) {
        if (binding != null && model != null) model.setFix(fix);
    }

    @Override public void onViewCreated(View view, Bundle state) {
        binding = FragmentHomeBinding.bind(view);
        model = new ViewModelProvider(this).get(HomeViewModel.class);
        adapter = new CapsuleAdapter(this);
        binding.capsules.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.capsules.setAdapter(adapter);
        binding.filters.check(chipId(model.filter));
        binding.filters.setOnCheckedStateChangeListener((group, checked) -> {
            if (!checked.isEmpty()) model.refresh(filter(checked.get(0)));
        });
        binding.refresh.setOnRefreshListener(() -> {
            locationRequested = false;
            requestLocationOnce();
            model.refresh(model.filter);
        });
        binding.retry.setOnClickListener(v -> {
            locationRequested = false;
            requestLocationOnce();
            model.refresh(model.filter);
        });
        binding.preview.setOnClickListener(v -> {
            model.startPreview();
            binding.filters.check(R.id.filter_all);
        });
        binding.exitPreview.setOnClickListener(v -> {
            model.exitPreview();
        });
        binding.readyBanner.setOnClickListener(v -> binding.filters.check(R.id.filter_ready));
        binding.write.setOnClickListener(v -> {
            Intent intent = new Intent(requireContext(), ComposeActivity.class);
            HomeViewModel.Fix fix = model.latestFix();
            if (fix != null) intent.putExtra("currentLat", fix.lat).putExtra("currentLng", fix.lng)
                    .putExtra("accuracy", fix.accuracy).putExtra("locationTime", fix.time);
            compose.launch(intent);
        });
        model.state.observe(getViewLifecycleOwner(), this::render);
        model.busy.observe(getViewLifecycleOwner(), busy -> adapter.setBusy(busy));
        model.action.observe(getViewLifecycleOwner(), action -> {
            if (action != null) {
                model.action.setValue(null);
                handle(action);
            }
        });
        if (model.state.getValue() == null) model.refresh(model.filter);
    }

    private void requestLocationOnce() {
        if (locationRequested || binding == null || !isAdded()) return;
        if (requireContext().checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
            }, REQ_LOCATION);
            return;
        }
        locationRequested = true;
        if (locationHelper == null) locationHelper = new LocationHelper(requireContext());
        locationHelper.requestOnce(new LocationHelper.Callback() {
            @Override public void onSuccess(LocationPayload payload) {
                if (binding == null || !isAdded() || payload == null) return;
                HomeViewModel.Fix fix = new HomeViewModel.Fix(
                        payload.currentLat, payload.currentLng, payload.accuracy, payload.locationTime);
                if (fix.valid()) onLocationAvailable(fix);
            }

            @Override public void onFail(String message) {
            }
        });
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_LOCATION && grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            locationRequested = false;
            requestLocationOnce();
        }
    }

    private void render(UiState<HomeViewModel.HomeData> state) {
        binding.exitPreview.setVisibility(model.isPreview() ? View.VISIBLE : View.GONE);
        binding.exitPreview.setText(model.isAutomaticPreview()
                ? "本机后端不可达 · 正在预览 · 重连" : "本地预览 · 返回联调");
        binding.preview.setVisibility(View.GONE);
        binding.refresh.setRefreshing(state.status == UiState.Status.LOADING);
        binding.empty.setVisibility(View.GONE);
        if (state.status != UiState.Status.SUCCESS) {
            binding.stats.setText(state.status == UiState.Status.LOADING ? "正在加载胶囊舱…" : "胶囊舱");
            binding.readyBanner.setVisibility(View.GONE);
        }
        if (state.status == UiState.Status.LOADING) {
            adapter.display(Collections.emptyList(), false);
            return;
        }
        if (state.status == UiState.Status.ERROR) {
            binding.empty.setVisibility(View.VISIBLE);
            binding.emptyMessage.setText(state.message == null ? "加载失败，请重试" : state.message);
            binding.retry.setVisibility(View.VISIBLE);
            if (BuildConfig.DEBUG) binding.preview.setVisibility(View.VISIBLE);
            return;
        }
        HomeViewModel.HomeData data = state.data;
        binding.stats.setText("封印中 " + data.sealed + " 枚   /   已开启 " + data.unlocked + " 枚");
        binding.readyBanner.setVisibility(data.ready > 0 ? View.VISIBLE : View.GONE);
        binding.readyBanner.setText("✨ 你有 " + data.ready + " 封信件已满足开启条件，点击查看");
        adapter.display(data.records, data.hasLocation);
        if (data.records.isEmpty()) {
            binding.empty.setVisibility(View.VISIBLE);
            binding.emptyMessage.setText(model.filter == CapsuleApi.Filter.ALL
                    ? "星空里还没有信件。点击右下角的＋，写给未来的自己。"
                    : "当前筛选下暂无胶囊");
            binding.retry.setVisibility(View.GONE);
        }
    }

    @Override public void open(CapsuleApi.Summary capsule) {
        if (model.isPreview()) {
            message("预览胶囊仅供查看样式");
            return;
        }
        if (capsule.status == 1) openDetail(capsule.id, false);
        else model.mutate(capsule.id, true);
    }

    @Override public void destroy(CapsuleApi.Summary capsule) {
        if (model.isPreview()) {
            message("预览胶囊仅供查看样式");
            return;
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("确认销毁这枚时空胶囊？")
                .setMessage("销毁后，原信、附件图片及所有回信记录将被永久清除且无法恢复。")
                .setNegativeButton("取消", null)
                .setPositiveButton("确认销毁", (dialog, which) -> model.mutate(capsule.id, false))
                .show();
    }

    private void handle(HomeViewModel.Action action) {
        ApiResponse<JsonObject> response = action.reply;
        if (response == null) {
            message("操作失败，请检查网络后重试");
            return;
        }
        if (response.isSuccess()) {
            if (!action.unlock) {
                SessionManager session = SessionManager.get(requireContext());
                CapsuleCacheCleaner.clear(requireContext(), session.serverUrl(), session.userId(), action.id);
            }
            if (action.unlock) openDetail(action.id, true);
            return;
        }
        if (!action.unlock && response.code == 4040) {
            SessionManager session = SessionManager.get(requireContext());
            CapsuleCacheCleaner.clear(requireContext(), session.serverUrl(), session.userId(), action.id);
            return;
        }
        JsonObject data = response.data;
        String title = "开启条件尚未满足";
        String text;
        switch (response.code) {
            case 4002:
                text = locationMessage(data, response.message);
                break;
            case 4003:
                title = "时光盲盒封印中";
                text = "时机未到，请静候缘分。开启的那一天，系统会悄悄通知你。";
                break;
            case 4004:
                text = timeMessage(data, "时间条件尚未满足");
                break;
            case 4005:
                text = timeMessage(data, "时间条件尚未满足") + "\n"
                        + (reached(data, "locationReached") ? "地点条件已满足" : locationMessage(data, null));
                break;
            case 4010:
                return; // Handled by AuthInterceptor.
            default:
                message(response.message == null ? "操作失败" : response.message);
                return;
        }
        new MaterialAlertDialogBuilder(requireContext()).setTitle(title).setMessage(text)
                .setPositiveButton("知道了", null).show();
    }

    private static String timeMessage(JsonObject data, String fallback) {
        if (reached(data, "timeReached")) return "时间条件已满足";
        return data != null && data.has("remainingSeconds") && data.get("remainingSeconds").isJsonPrimitive()
                ? CapsuleAdapter.countdown(data.get("remainingSeconds").getAsLong()) : fallback;
    }

    private static boolean reached(JsonObject data, String key) {
        return data != null && data.has(key) && data.get(key).isJsonPrimitive() && data.get(key).getAsBoolean();
    }

    private static String locationMessage(JsonObject data, String fallback) {
        if (data != null && data.has("hasLeftSinceCreate") && !reached(data, "hasLeftSinceCreate"))
            return "你在目标地点附近封存了它，离开此区域一次后再次回到这里即可开启";
        String text = fallback == null ? "尚未满足地点条件" : fallback;
        if (data == null) return text;
        return text + meters(data, "currentDistance", "当前距离目标约 ")
                + meters(data, "unlockRadius", "需进入目标半径 ")
                + meters(data, "remainingDistance", "距允许范围还差 ");
    }

    private static String meters(JsonObject data, String key, String label) {
        return data.has(key) && data.get(key).isJsonPrimitive()
                ? "\n" + label + data.get(key).getAsString() + " 米" : "";
    }

    private void openDetail(long id, boolean justUnlocked) {
        Intent intent = new Intent().setClassName(requireContext(), requireContext().getPackageName() + ".CapsuleDetailActivity")
                .putExtra("capsuleId", id);
        if (justUnlocked) intent.putExtra("justUnlocked", true);
        try {
            detail.launch(intent);
        } catch (ActivityNotFoundException ignored) {
            message("胶囊详情页面待接入");
        }
    }

    private void message(String text) {
        Toast.makeText(requireContext(), text, Toast.LENGTH_SHORT).show();
    }

    private static CapsuleApi.Filter filter(int id) {
        if (id == R.id.filter_sealed) return CapsuleApi.Filter.SEALED;
        if (id == R.id.filter_ready) return CapsuleApi.Filter.READY;
        if (id == R.id.filter_unlocked) return CapsuleApi.Filter.UNLOCKED;
        return CapsuleApi.Filter.ALL;
    }

    private static int chipId(CapsuleApi.Filter filter) {
        switch (filter) {
            case SEALED: return R.id.filter_sealed;
            case READY: return R.id.filter_ready;
            case UNLOCKED: return R.id.filter_unlocked;
            default: return R.id.filter_all;
        }
    }

    @Override public void onStart() {
        super.onStart();
        binding.capsules.post(ticker);
        requestLocationOnce();
    }

    @Override public void onStop() {
        binding.capsules.removeCallbacks(ticker);
        super.onStop();
    }

    @Override public void onDestroyView() {
        binding.capsules.setAdapter(null);
        if (locationHelper != null) {
            locationHelper.destroy();
            locationHelper = null;
        }
        binding = null;
        super.onDestroyView();
    }
}