package com.timespace.mailbox;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.os.Build;

public final class NotificationChannels {
    public static final String CHANNEL_ID = "capsule_ready";
    private NotificationChannels() {}

    public static void ensure(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager nm = context.getSystemService(NotificationManager.class);
            if (nm == null) return;
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL_ID, "时空信箱提醒", NotificationManager.IMPORTANCE_DEFAULT);
            ch.setDescription("胶囊满足开启条件或盲盒到期提醒");
            nm.createNotificationChannel(ch);
        }
    }
}