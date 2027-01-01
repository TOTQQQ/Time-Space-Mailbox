package com.timespace.mailbox;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.AbsoluteSizeSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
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
        Context context = view.getRoot().getContext();
        MailSkin.show(view.skin, capsule.themeStyle, capsule.status == 1);
        view.title.setText(capsule.title);
        bindCardSurface(view, capsule);
        bindStatus(view, capsule);
        bindMetadata(view, capsule);
        bindConditions(view, capsule);
        bindBusy(view);
        view.getRoot().setOnClickListener(v -> { if (!busy) listener.open(capsule); });
        view.getRoot().setOnLongClickListener(v -> {
            if (!busy) listener.destroy(capsule);
            return true;
        });
        bindPressFeedback(view.getRoot());
    }

    /** 深紫渐变卡片 + 随皮肤变化的主色描边与柔和光晕。 */
    private void bindCardSurface(ItemCapsuleBinding view, CapsuleApi.Summary capsule) {
        Context context = view.getRoot().getContext();
        float density = context.getResources().getDisplayMetrics().density;
        boolean unlocked = capsule.status == 1;

        GradientDrawable card = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{unlocked ? 0x3D2A2334 : 0x592E2440, unlocked ? 0x33221B2C : 0x47241C2E});
        card.setCornerRadius(20 * density);
        card.setStroke((int) (1 * density),
                unlocked ? 0x33FFFFFF : MailSkin.accent(capsule.themeStyle, 0x59));
        view.getRoot().setBackground(card);
        view.getRoot().setClipToOutline(false);

        int glowAlpha = capsule.ready() ? 0x55 : unlocked ? 0x14 : 0x2E;
        GradientDrawable glow = new GradientDrawable();
        glow.setShape(GradientDrawable.OVAL);
        glow.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        glow.setGradientRadius(52 * density);
        glow.setColors(new int[]{MailSkin.accent(capsule.themeStyle, glowAlpha), 0x00000000});
        view.glow.setBackground(glow);

        view.skin.setAlpha(unlocked ? 0.88f : 1f);
        view.artZone.setScaleX(capsule.ready() ? 1.02f : 1f);
        view.artZone.setScaleY(capsule.ready() ? 1.02f : 1f);
    }

    /** 状态胶囊：图标 + 文案，配色随状态变化。 */
    private void bindStatus(ItemCapsuleBinding view, CapsuleApi.Summary capsule) {
        Context context = view.getRoot().getContext();
        float density = context.getResources().getDisplayMetrics().density;
        boolean sealed = capsule.status == 0;
        boolean ready = capsule.ready();
        int accent = ready ? 0xFFF5D9AE : sealed ? 0xFFF3CC9F : 0xFFC3AEBB;
        int icon = ready ? R.drawable.ic_unlock : sealed ? R.drawable.ic_lock : R.drawable.ic_unlock;

        view.status.setText(ready ? "待开启" : sealed ? "封印中" : "已开启");
        view.status.setTextColor(accent);
        view.statusIcon.setImageResource(icon);
        view.statusIcon.setImageTintList(android.content.res.ColorStateList.valueOf(accent));

        GradientDrawable chip = new GradientDrawable();
        chip.setCornerRadius(9 * density);
        chip.setColor((accent & 0x00FFFFFF) | (ready ? 0x33 : sealed ? 0x26 : 0x1F));
        view.statusChip.setBackground(chip);
    }

    private void bindMetadata(ItemCapsuleBinding view, CapsuleApi.Summary capsule) {
        Context context = view.getRoot().getContext();
        float density = context.getResources().getDisplayMetrics().density;
        boolean unlocked = capsule.status == 1;
        int accent = unlocked ? 0xFFC3AEBB : MailSkin.accent(capsule.themeStyle);

        GradientDrawable pill = new GradientDrawable();
        pill.setCornerRadius(8 * density);
        pill.setColor((accent & 0x00FFFFFF) | 0x26);
        view.moodTag.setBackground(pill);
        view.moodTag.setTextColor(accent);
        show(view.moodTag, present(capsule.moodTag) ? capsule.moodTag : null);

        show(view.createdAt, present(capsule.createdAt) ? "封存于 " + dayLabel(capsule.createdAt) : null);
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

    /** 第三~五行：倒计时（或状态提示）与条件补充信息。 */
    private void bindConditions(ItemCapsuleBinding view, CapsuleApi.Summary capsule) {
        Context context = view.getRoot().getContext();
        String time = null;
        String distance = null;
        CharSequence value;
        String hint;

        if (capsule.status == 1) {
            hint = "已开启";
            value = "随时可读";
            view.countdownValue.setTextColor(0xFFC3AEBB);
        } else if (capsule.ready()) {
            hint = "已满足开启条件";
            value = "点击开启这段记忆";
            view.countdownValue.setTextColor(0xFFF3CC9F);
        } else if (capsule.unlockType == 4) {
            hint = "距离开启还有";
            value = "时光盲盒 · 未知某天";
            view.countdownValue.setTextColor(0xFFF3CC9F);
        } else if (capsule.unlockType == 1 || capsule.unlockType == 3) {
            hint = "距离开启还有";
            Long deadline = epochSeconds(capsule.unlockTime);
            value = deadline == null ? "开启时间待同步"
                    : countdownText(context, Math.max(0, deadline - System.currentTimeMillis() / 1000));
            view.countdownValue.setTextColor(0xFFF3CC9F);
        } else {
            hint = "开启条件";
            value = "到达指定地点后开启";
            view.countdownValue.setTextColor(0xFFF3CC9F);
        }

        if (capsule.status == 0 && (capsule.unlockType == 2 || capsule.unlockType == 3)) {
            time = "开启地点：" + (present(capsule.locationName) ? capsule.locationName : "指定地点");
            if (capsule.unlockRadius != null) time += "（" + capsule.unlockRadius + " 米内）";
            distance = hasLocation && capsule.currentDistance != null
                    ? String.format(Locale.CHINA, "距目标地点约 %.0f 米", capsule.currentDistance)
                    : capsule.unlockType == 2 ? "需要定位" : "待定位判断";
        }


        view.countdownHint.setText(hint);
        view.countdownValue.setText(value);
        show(view.time, time);
        show(view.distance, distance);
    }

    private static void show(TextView view, String text) {
        view.setText(text);
        view.setVisibility(text == null ? View.GONE : View.VISIBLE);
    }

    /** 按压时轻微缩放并回弹。 */
    private static void bindPressFeedback(View root) {
        root.setOnTouchListener((v, event) -> {
            if (!v.isEnabled()) return false;
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    v.animate().scaleX(0.975f).scaleY(0.975f).setDuration(90).start();
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    v.animate().scaleX(1f).scaleY(1f).setDuration(160).start();
                    break;
                default:
                    break;
            }
            return false;
        });
    }

    private static Long epochSeconds(String value) {
        if (value == null) return null;
        try {
            return LocalDateTime.parse(value, SERVER_TIME).atZone(SERVER_ZONE).toInstant().getEpochSecond();
        } catch (DateTimeParseException ignored) {
            return null;
        }
    }

    /** 封存日期：2026-12-30 22:14:38 → 2026.12.30 */
    private static String dayLabel(String value) {
        try {
            return LocalDateTime.parse(value, SERVER_TIME).format(DateTimeFormatter.ofPattern("uuuu.MM.dd"));
        } catch (DateTimeParseException ignored) {
            return value;
        }
    }

    /** 倒计时：数字 20sp 香槟金加粗，单位 12sp 次级；天数为 0 时隐藏天数。 */
    static CharSequence countdownText(Context context, long seconds) {
        if (seconds <= 0) return "时间条件已满足";
        long days = seconds / 86400;
        long hours = seconds / 3600 % 24;
        long minutes = seconds / 60 % 60;
        long secs = seconds % 60;
        int unit = context.getColor(R.color.secondary_text);
        SpannableStringBuilder text = new SpannableStringBuilder();
        if (days > 0) appendUnit(text, context, days, "天", unit);
        appendUnit(text, context, hours, "小时", unit);
        appendUnit(text, context, minutes, "分", unit);
        appendUnit(text, context, secs, "秒", unit);
        return text;
    }

    private static void appendUnit(SpannableStringBuilder text, Context context,
                                   long value, String unit, int unitColor) {
        if (text.length() > 0) text.append(" ");
        int numberStart = text.length();
        text.append(String.valueOf(value));
        text.setSpan(new AbsoluteSizeSpan(20, true), numberStart, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        text.setSpan(new StyleSpan(android.graphics.Typeface.BOLD), numberStart, text.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        text.setSpan(new ForegroundColorSpan(context.getColor(R.color.gold)), numberStart, text.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        int unitStart = text.length();
        text.append(unit);
        text.setSpan(new AbsoluteSizeSpan(12, true), unitStart, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        text.setSpan(new ForegroundColorSpan(unitColor), unitStart, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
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
