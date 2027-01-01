package com.timespace.mailbox;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.timespace.mailbox.databinding.SheetSkinPickerBinding;

/** 皮肤选择的底部弹窗：胶囊与信封共用，支持预览、选中态与确认保存。 */
final class SkinPickerSheet {
    interface Callback {
        void onConfirm(int skinIndex);
    }

    private final Context context;
    private final boolean capsule;
    private final int capsuleIndex;
    private final Callback callback;
    private final SheetSkinPickerBinding binding;
    private final BottomSheetDialog dialog;
    private final View[] cards = new View[MailSkin.NAMES.length];
    private int selected;

    SkinPickerSheet(Context context, boolean capsule, int capsuleIndex, int selectedIndex, Callback callback) {
        this.context = context;
        this.capsule = capsule;
        this.capsuleIndex = capsuleIndex;
        this.callback = callback;
        this.selected = selectedIndex;
        binding = SheetSkinPickerBinding.inflate(LayoutInflater.from(context));
        dialog = new BottomSheetDialog(context);
        dialog.setContentView(binding.getRoot());
        binding.sheetTitle.setText(capsule ? "默认胶囊皮肤" : "默认信封皮肤");
        binding.sheetHint.setText("新胶囊将自动套用所选样式，历史胶囊与已有草稿不受影响");
        buildGrid();
        binding.sheetConfirm.setOnClickListener(v -> {
            dialog.dismiss();
            callback.onConfirm(selected);
        });
    }

    private void buildGrid() {
        LinearLayout grid = binding.sheetGrid;
        float density = context.getResources().getDisplayMetrics().density;
        for (int row = 0; row < 3; row++) {
            LinearLayout line = new LinearLayout(context);
            line.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams lineParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            if (row > 0) lineParams.topMargin = (int) (10 * density);
            line.setLayoutParams(lineParams);
            for (int column = 0; column < 3; column++) {
                int index = row * 3 + column;
                View card = buildCard(index, density);
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                        0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                if (column > 0) params.leftMargin = (int) (10 * density);
                card.setLayoutParams(params);
                line.addView(card);
                cards[index] = card;
            }
            grid.addView(line);
        }
        renderSelection();
    }

    private View buildCard(int index, float density) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
        card.setPadding(0, (int) (10 * density), 0, (int) (8 * density));
        card.setClickable(true);
        card.setFocusable(true);

        ImageView art = new ImageView(context);
        art.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, (int) (52 * density)));
        art.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int capsuleIdx = capsule ? index : capsuleIndex;
        int letterIdx = capsule ? capsuleIndex : index;
        MailSkin.show(art, MailSkin.pair(capsuleIdx, letterIdx), !capsule);
        card.addView(art);

        TextView name = new TextView(context);
        LinearLayout.LayoutParams nameParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        nameParams.topMargin = (int) (6 * density);
        name.setLayoutParams(nameParams);
        name.setText(MailSkin.NAMES[index]);
        name.setTextSize(11);
        name.setTextColor(context.getColor(R.color.secondary_text));
        card.addView(name);

        card.setOnClickListener(v -> {
            selected = index;
            renderSelection();
        });
        return card;
    }

    private void renderSelection() {
        float density = context.getResources().getDisplayMetrics().density;
        for (int index = 0; index < cards.length; index++) {
            GradientDrawable background = new GradientDrawable();
            background.setCornerRadius(14 * density);
            boolean active = index == selected;
            background.setColor(active ? 0x33F3CC9F : 0x14FFFFFF);
            background.setStroke((int) (active ? 1.5f * density : 1 * density),
                    active ? context.getColor(R.color.gold) : 0x1FFFFFFF);
            cards[index].setBackground(background);
        }
    }

    void show() { dialog.show(); }
}
