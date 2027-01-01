package com.timespace.mailbox;

import android.content.Context;
import android.content.SharedPreferences;
import com.google.gson.Gson;
import com.google.gson.JsonParseException;

final class ComposeDraftManager {
    static final class Draft {
        String title = "", content = "", mood = "期许", locationName, locationAddress;
        boolean customMood;
        int type = 1, radius = 300, style = 1;
        long time;
        Double lat, lng;
        String range = "RANDOM_30_DAYS";
        String requestId, requestPayload;
    }

    private final SharedPreferences preferences;
    private final String key;
    private final Gson gson = new Gson();

    ComposeDraftManager(Context context, String server, long user, long parent) {
        preferences = context.getSharedPreferences("compose_drafts", Context.MODE_PRIVATE);
        key = server + "_" + user + (parent > 0 ? "_parent_" + parent : "");
    }

    Draft load() {
        try {
            return gson.fromJson(preferences.getString(key, null), Draft.class);
        } catch (JsonParseException ignored) {
            return null;
        }
    }

    void save(Draft draft) { preferences.edit().putString(key, gson.toJson(draft)).apply(); }
    void clear() { preferences.edit().remove(key).apply(); }
}
