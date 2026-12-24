package com.timespace.mailbox;

import androidx.annotation.NonNull;
import androidx.room.Entity;

@Entity(tableName = "capsule_replies",
        primaryKeys = {"serverUrl", "userId", "capsuleId", "id"})
public class CapsuleReplyEntity {
    @NonNull public String serverUrl = "";
    public long userId;
    public long capsuleId;
    public long id;
    public String replyContent;
    public String createdAt;
    public Long compareImageFileId;
    public long syncedAt;
}