package com.timespace.mailbox;

import androidx.annotation.NonNull;
import androidx.room.Entity;

@Entity(tableName = "capsules",
        primaryKeys = {"serverUrl", "userId", "id"})
public class CapsuleEntity {
    @NonNull public String serverUrl = "";
    public long userId;
    public long id;
    public String title;
    public String moodTag;
    public int themeStyle;
    public String createdAt;
    public int replyCount;
    public int status;
    public boolean canOpen;
    public int unlockType;
    public String unlockTime;
    public Double currentDistance;
    // 以下两条仅 status==1 时允许落库，防剧透
    public String content;
    public Long imageFileId;
    public long syncedAt;
}