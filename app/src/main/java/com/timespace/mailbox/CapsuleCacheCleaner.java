package com.timespace.mailbox;

import android.content.Context;
import com.bumptech.glide.Glide;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class CapsuleCacheCleaner {
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();

    private CapsuleCacheCleaner() {}

    /** 销毁胶囊时调用：清 Room + Glide 缓存 */
    public static void clear(Context context, String serverUrl, long userId, long capsuleId) {
        Context app = context.getApplicationContext();
        IO.execute(() -> {
            CapsuleDao dao = AppDatabase.get(app).capsuleDao();
            dao.deleteReplies(serverUrl, userId, capsuleId);
            dao.deleteCapsule(serverUrl, userId, capsuleId);
            Glide.get(app).clearMemory();
            Glide.get(app).clearDiskCache();
        });
    }

    /** 切换账号/服务器时清该账号缓存（隔离） */
    public static void clearAccount(Context context, String serverUrl, long userId) {
        Context app = context.getApplicationContext();
        IO.execute(() -> {
            CapsuleDao dao = AppDatabase.get(app).capsuleDao();
            dao.clearReplies(serverUrl, userId);
            dao.clearCapsules(serverUrl, userId);
        });
    }
}