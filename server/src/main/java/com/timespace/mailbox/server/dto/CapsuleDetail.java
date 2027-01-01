package com.timespace.mailbox.server.dto;

import lombok.Data;

import java.util.List;

/**
 * 胶囊详情：status=0 时 content / imageFileId 为 null；status=1 返回全文、附件与回信列表。
 */
@Data
public class CapsuleDetail {
    private Long id;
    private Long parentCapsuleId;
    private String title;
    private String content;
    private Long imageFileId;
    private String moodTag;
    private Integer themeStyle;
    private Integer unlockType;
    private String randomRangeType;
    private String unlockTime;
    private Double targetLat;
    private Double targetLng;
    private String locationName;
    private String locationAddress;
    private Integer unlockRadius;
    private Long currentDistance;
    private Boolean hasLeftSinceCreate;
    private Integer status;
    private Boolean canOpen;
    private Integer notifiedReady;
    private Integer replyCount;
    private String createdAt;
    private String unlockedAt;
    private List<ReplyItem> replies;
}
