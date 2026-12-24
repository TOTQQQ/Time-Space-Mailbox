package com.timespace.mailbox;

import android.content.Context;
import java.util.List;

public final class CapsuleCacheReader {
    private CapsuleCacheReader() {}

    public static List<CapsuleEntity> loadCapsules(Context ctx, String serverUrl, long userId) {
        return AppDatabase.get(ctx).capsuleDao().capsules(serverUrl, userId);
    }

    public static CapsuleEntity loadCapsule(Context ctx, String serverUrl, long userId, long id) {
        return AppDatabase.get(ctx).capsuleDao().capsule(serverUrl, userId, id);
    }

    public static List<CapsuleReplyEntity> loadReplies(Context ctx, String serverUrl, long userId, long capsuleId) {
        return AppDatabase.get(ctx).capsuleDao().replies(serverUrl, userId, capsuleId);
    }
}