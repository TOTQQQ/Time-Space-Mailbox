package com.timespace.mailbox;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * 个人资料的本地镜像：按「服务器 + 账号」隔离保存，仅用于首屏快速回显与离线兜底，
 * 真实数据以服务端为准。切换账号不会串用上一个账号的资料。
 */
final class ProfileStore {
    private final Context app;
    private final SharedPreferences prefs;

    private ProfileStore(Context context) {
        app = context.getApplicationContext();
        SessionManager session = SessionManager.get(app);
        prefs = app.getSharedPreferences("profile_" + session.userId() + "_"
                + Math.abs(session.serverUrl().hashCode()), Context.MODE_PRIVATE);
    }

    static ProfileStore get(Context context) { return new ProfileStore(context); }

    void save(ProfileApi.Profile profile) {
        if (profile == null) return;
        prefs.edit()
                .putString("nickname", profile.nickname)
                .putString("signature", profile.signature)
                .putString("birthday", profile.birthday)
                .putLong("avatarFileId", profile.avatarFileId == null ? 0 : profile.avatarFileId)
                .putInt("capsuleSkin", skin(profile.defaultCapsuleSkin))
                .putInt("letterSkin", skin(profile.defaultLetterSkin))
                .putBoolean("animation", profile.animationEnabled == null || profile.animationEnabled)
                .putBoolean("remind", profile.remindEnabled == null || profile.remindEnabled)
                .putString("createdAt", profile.createdAt)
                .putInt("daysSinceJoin", profile.daysSinceJoin == null ? 1 : profile.daysSinceJoin)
                .apply();
        if (profile.birthday != null) SessionManager.get(app).setBirthday(profile.birthday);
    }

    private static int skin(Integer value) { return value == null || value < 1 ? 1 : value; }

    String nickname() { return prefs.getString("nickname", null); }
    String signature() { return prefs.getString("signature", null); }
    String birthday() { return prefs.getString("birthday", null); }
    long avatarFileId() { return prefs.getLong("avatarFileId", 0); }
    int capsuleSkin() { return skin(prefs.getInt("capsuleSkin", 1)); }
    int letterSkin() { return skin(prefs.getInt("letterSkin", 1)); }
    boolean animationEnabled() { return prefs.getBoolean("animation", true); }
    boolean remindEnabled() { return prefs.getBoolean("remind", true); }
    int daysSinceJoin() { return prefs.getInt("daysSinceJoin", 1); }

    /** 展示用昵称：未设置时回落到登录名。 */
    String displayName() {
        String nickname = nickname();
        if (nickname != null && !nickname.trim().isEmpty()) return nickname.trim();
        String username = SessionManager.get(app).username();
        return username.isEmpty() ? "未登录" : username;
    }

    void clear() { prefs.edit().clear().apply(); }
}
