package com.timespace.mailbox.server.dto;

import lombok.Data;

@Data
public class ReplyItem {
    private Long id;
    private String replyContent;
    private String createdAt;
    private Long compareImageFileId;
}
