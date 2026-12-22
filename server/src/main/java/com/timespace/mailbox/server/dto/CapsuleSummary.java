package com.timespace.mailbox.server.dto;

import lombok.Data;

/**
 * 胶囊列表摘要（PRD 10.3）。封印态强制隐藏 content / imageFileId / 盲盒 unlockTime。
 */
@Data
public class CapsuleSummary {
    private Long id;
    private String title;
    private String moodTag;
    private Integer themeStyle;
    private Integer unlockType;
    private String randomRangeType;
    private String unlockTime;
    private String locationName;
    private Integer unlockRadius;
    private Long currentDistance;
    private Integer status;
    private Boolean canOpen;
    private Integer notifiedReady;
    private Integer replyCount;
    private String content;
    private Long imageFileId;
    private String createdAt;
    private Boolean hasLeftSinceCreate;
}
