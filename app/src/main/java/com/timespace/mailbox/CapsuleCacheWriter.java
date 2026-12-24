package com.timespace.mailbox;

import java.util.ArrayList;
import java.util.List;

public final class CapsuleCacheWriter {
    private CapsuleCacheWriter() {}

    public static CapsuleEntity fromSummary(String serverUrl, long userId, CapsuleApi.Summary s) {
        CapsuleEntity e = new CapsuleEntity();
        e.serverUrl = serverUrl;
        e.userId = userId;
        e.id = s.id;
        e.title = s.title;
        e.moodTag = s.moodTag;
        e.themeStyle = s.themeStyle;
        e.createdAt = s.createdAt;
        e.replyCount = s.replyCount;
        e.status = s.status;
        e.canOpen = s.canOpen;
        e.unlockType = s.unlockType;
        // 防剧透清洗
        if (s.status == 0) {
            e.content = null;
            e.imageFileId = null;
            e.unlockTime = (s.unlockType == 4) ? null : s.unlockTime;
        } else {
            e.unlockTime = s.unlockTime;
        }
        e.currentDistance = s.currentDistance;
        e.syncedAt = System.currentTimeMillis();
        return e;
    }

    public static List<CapsuleEntity> fromSummaries(String serverUrl, long userId, List<CapsuleApi.Summary> list) {
        List<CapsuleEntity> out = new ArrayList<>();
        if (list != null) for (CapsuleApi.Summary s : list) out.add(fromSummary(serverUrl, userId, s));
        return out;
    }

    public static CapsuleReplyEntity fromReply(String serverUrl, long userId, long capsuleId, DetailApi.Reply r) {
        CapsuleReplyEntity e = new CapsuleReplyEntity();
        e.serverUrl = serverUrl;
        e.userId = userId;
        e.capsuleId = capsuleId;
        e.id = r.id;
        e.replyContent = r.replyContent;
        e.createdAt = r.createdAt;
        e.compareImageFileId = r.compareImageFileId;
        e.syncedAt = System.currentTimeMillis();
        return e;
    }
}