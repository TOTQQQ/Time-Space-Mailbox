package com.timespace.mailbox;

import android.graphics.Color;
import android.widget.ImageView;

/** Values 1–9 denote matching sets, followed by cyclic envelope offsets for mixed pairs. */
final class MailSkin {
    static final String[] NAMES = {"深空星辰", "极光幻夜", "暖金手账", "月轨星盘", "牛皮邮包", "樱花春日", "深海梦境", "落日余晖", "白金刻面"};
    /** 与各套皮肤对应的主题强调色，用于卡片描边与柔和光晕。 */
    private static final int[] ACCENTS = {0xFF9BB4F0, 0xFF7FE0D2, 0xFFF0C98A, 0xFFC2A6E8, 0xFFD8B08A,
            0xFFF3B6C8, 0xFF7FC8E8, 0xFFF5B07F, 0xFFD5D5E6};
    private static final int[] CAPSULE = {R.drawable.capsule_stars, R.drawable.capsule_aurora, R.drawable.capsule_journal, R.drawable.capsule_orbit, R.drawable.capsule_parcel, R.drawable.capsule_blossom, R.drawable.capsule_sea, R.drawable.capsule_sun, R.drawable.capsule_platinum};
    private static final int[] LETTER = {R.drawable.letter_stars, R.drawable.letter_aurora, R.drawable.letter_journal, R.drawable.letter_orbit, R.drawable.letter_parcel, R.drawable.letter_blossom, R.drawable.letter_sea, R.drawable.letter_sun, R.drawable.letter_platinum};

    static int capsule(int style) {
        return valid(style) ? (style - 1) % NAMES.length : 0;
    }

    static int letter(int style) {
        return valid(style) ? (capsule(style) + (style - 1) / NAMES.length) % NAMES.length : 0;
    }

    static int pair(int capsule, int letter) {
        return 1 + capsule + NAMES.length * Math.floorMod(letter - capsule, NAMES.length);
    }

    private static boolean valid(int style) {
        return style >= 1 && style <= NAMES.length * NAMES.length;
    }

    static String label(int style) {
        return NAMES[capsule(style)] + "胶囊 · " + NAMES[letter(style)] + "信封";
    }

    /** 皮肤主题强调色。 */
    static int accent(int style) {
        return ACCENTS[capsule(style)];
    }

    /** 带透明度的主题色，用于描边与光晕。 */
    static int accent(int style, int alpha) {
        return Color.argb(alpha, Color.red(accent(style)), Color.green(accent(style)), Color.blue(accent(style)));
    }

    static void show(ImageView view, int style, boolean envelope) {
        int index = envelope ? letter(style) : capsule(style);
        view.setImageResource(envelope ? LETTER[index] : CAPSULE[index]);
        view.setContentDescription(NAMES[index] + (envelope ? "信封" : "胶囊"));
    }
}
