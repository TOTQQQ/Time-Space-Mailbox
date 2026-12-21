package com.timespace.mailbox;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.graphics.drawable.GradientDrawable;
import androidx.recyclerview.widget.RecyclerView;
import com.timespace.mailbox.databinding.ItemCapsuleBinding;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

final class CapsuleAdapter extends RecyclerView.Adapter<CapsuleAdapter.Holder> {
    interface Listener {
        void open(CapsuleApi.Summary capsule);
        void destroy(CapsuleApi.Summary capsule);
    }

    private static final DateTimeFormatter SERVER_TIME = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss");
    private static final ZoneId SERVER_ZONE = ZoneId.of("Asia/Shanghai");
    private final Listener listener;
    private List<CapsuleApi.Summary> capsules = Collections.emptyList();
    private boolean hasLocation;
    private boolean busy;

    CapsuleAdapter(Listener listener) { this.listener = listener; }

    void display(List<CapsuleApi.Summary> capsules, boolean hasLocation) {
        this.capsules = capsules;
        this.hasLocation = hasLocation;
        notifyDataSetChanged();
    }

    void setBusy(boolean busy) {
        this.busy = busy;
        notifyItemRangeChanged(0, getItemCount(), "busy");
    }

    void tick() { notifyItemRangeChanged(0, getItemCount(), "clock"); }

    @Override public int getItemCount() { return capsules.size(); }

    @Override public Holder onCreateViewHolder(ViewGroup parent, int type) {
        return new Holder(ItemCapsuleBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override public void onBindViewHolder(Holder holder, int position) {
        CapsuleApi.Summary capsule = capsules.get(position);
        ItemCapsuleBinding view = holder.view;
        view.title.setText(capsule.title);
        bindMetadata(view, capsule);
        boolean sealed = capsule.status == 0;
        view.status.setText(capsule.ready() ? "待开启" : sealed ? "封印中" : "已开启");
        view.status.setTextColor(holder.itemView.getContext().getColor(capsule.ready() ? R.color.aqua
                : sealed ? R.color.secondary_text : R.color.gold));
        view.getRoot().setStrokeColor(holder.itemView.getContext().getColor(
                sealed && capsule.unlockType == 4 || capsule.ready() ? R.color.aqua : R.color.stroke));
        view.getRoot().setOnClickListener(v -> { if (!busy) listener.open(capsule); });
        view.getRoot().setOnLongClickListener(v -> {
            if (!busy) listener.destroy(capsule);
            return true;
        });
        bindConditions(view, capsule);
        bindBusy(view);
    }

    private void bindMetadata(ItemCapsuleBinding view, CapsuleApi.Summary capsule) {
        var context = view.getRoot().getContext();
        int surface = capsule.themeStyle == 2 ? R.color.capsule_aurora
                : capsule.themeStyle == 3 ? R.color.capsule_warm : R.color.card;
        int accent = capsule.themeStyle == 2 ? R.color.aqua
                : capsule.themeStyle == 3 ? R.color.gold : R.color.secondary_text;
        view.getRoot().setCardBackgroundColor(context.getColor(surface));
        GradientDrawable pill = new GradientDrawable();
        pill.setShape(GradientDrawable.RECTANGLE);
        pill.setCornerRadius(100 * context.getResources().getDisplayMetrics().density);
        pill.setColor(context.getColor(R.color.night));
        view.moodTag.setBackground(pill);
        view.moodTag.setTextColor(context.getColor(accent));
        show(view.moodTag, present(capsule.moodTag) ? capsule.moodTag : null);
        show(view.createdAt, present(capsule.createdAt) ? "封存于 " + capsule.createdAt : null);
        show(view.replyCount, capsule.status == 1 ? "已回信 " + capsule.replyCount + " 条" : null);
    }

    private static boolean present(String value) {
        return value != null && !value.trim().isEmpty();
    }

    @Override public void onBindViewHolder(Holder holder, int position, List<Object> payloads) {
        if (payloads.isEmpty()) {
            onBindViewHolder(holder, position);
            return;
        }
        if (payloads.contains("busy")) bindBusy(holder.view);
        if (payloads.contains("clock")) bindConditions(holder.view, capsules.get(position));
    }

    private void bindBusy(ItemCapsuleBinding view) {
        view.getRoot().setEnabled(!busy);
        view.getRoot().setAlpha(busy ? 0.65f : 1f);
    }

    private void bindConditions(ItemCapsuleBinding view, CapsuleApi.Summary capsule) {
        String time = null;
        String distance = null;
        if (capsule.status == 0) {
            if (capsule.unlockType == 4) {
                time = "时光盲盒 · 未知某天开启 ❓";
            } else {
                if (capsule.unlockType == 1 || capsule.unlockType == 3) time = timeLabel(capsule.unlockTime);
                if (capsule.unlockType == 2 || capsule.unlockType == 3) {
                    distance = hasLocation && capsule.currentDistance != null
                            ? String.format(Locale.CHINA, "距目标地点约 %.0f 米", capsule.currentDistance)
                            : capsule.unlockType == 2 ? "需要定位" : "待定位判断";
                }
            }
        }
        show(view.time, time);
        show(view.distance, distance);
    }

    private static void show(TextView view, String text) {
        view.setText(text);
        view.setVisibility(text == null ? View.GONE : View.VISIBLE);
    }

    private static String timeLabel(String value) {
        if (value == null) return "开启时间待同步";
        try {
            long deadline = LocalDateTime.parse(value, SERVER_TIME).atZone(SERVER_ZONE).toInstant().toEpochMilli();
            return countdown(Math.max(0, (deadline - System.currentTimeMillis() + 999) / 1000));
        } catch (DateTimeParseException ignored) {
            return "开启时间待同步";
        }
    }

    static String countdown(long seconds) {
        if (seconds <= 0) return "时间条件已满足";
        return String.format(Locale.CHINA, "距离开启还有 %d 天 %02d 小时 %02d 分 %02d 秒",
                seconds / 86400, seconds / 3600 % 24, seconds / 60 % 60, seconds % 60);
    }

    static final class Holder extends RecyclerView.ViewHolder {
        final ItemCapsuleBinding view;
        Holder(ItemCapsuleBinding view) {
            super(view.getRoot());
            this.view = view;
        }
    }
}
