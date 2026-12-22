package com.timespace.mailbox;

import android.content.Context;
import android.content.SharedPreferences;
import okhttp3.HttpUrl;

public final class SessionManager {
    private static SessionManager instance;
    final SharedPreferences prefs;
    final Context app;
    private SessionManager(Context context) {
        app = context.getApplicationContext();
        prefs = app.getSharedPreferences("session", Context.MODE_PRIVATE);
    }
    public static synchronized SessionManager get(Context context) {
        if (instance == null) instance = new SessionManager(context);
        return instance;
    }
    static final String EMULATOR_SERVER = "http://10.0.2.2:8080/";
    public String serverUrl() { return prefs.getString("serverUrl", EMULATOR_SERVER); }
    public String token() { return prefs.getString("token", ""); }
    public long userId() { return prefs.getLong("userId", 0); }
    public String username() { return prefs.getString("username", ""); }
    public String birthday() { return prefs.getString("birthday", null); }
    public boolean isDemoAccount() { return prefs.getBoolean("isDemoAccount", false); }
    public synchronized void setServerUrl(String value) {
        HttpUrl url = HttpUrl.get(value.trim());
        if (!url.username().isEmpty() || !url.password().isEmpty() || url.query() != null
                || url.fragment() != null || !url.encodedPath().equals("/"))
            throw new IllegalArgumentException("请输入服务器根地址");
        if (!url.toString().equals(serverUrl()))
            prefs.edit().clear().putString("serverUrl", url.toString()).apply();
    }
    public synchronized void save(String token, long id, String name, String birthday, boolean demo) {
        prefs.edit().putString("token", token).putLong("userId", id).putString("username", name)
                .putString("birthday", birthday).putBoolean("isDemoAccount", demo).apply();
    }
    public synchronized void setBirthday(String value) {
        prefs.edit().putString("birthday", value).apply();
    }
    public synchronized void logout() {
        prefs.edit().clear().putString("serverUrl", serverUrl()).apply();
    }
}
