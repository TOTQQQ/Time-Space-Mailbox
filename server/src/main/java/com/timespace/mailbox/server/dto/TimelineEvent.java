package com.timespace.mailbox.server.dto;

import lombok.Data;

@Data
public class TimelineEvent {
    private Long capsuleId;
    /** CREATE / UNLOCK / REPLY */
    private String eventType;
    private String title;
    private String eventTime;
    private String snippet;
    private Long imageFileId;
}
