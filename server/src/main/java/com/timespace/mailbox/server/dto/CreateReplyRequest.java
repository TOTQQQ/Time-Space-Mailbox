package com.timespace.mailbox.server.dto;

import lombok.Data;

@Data
public class CreateReplyRequest {
    private String clientRequestId;
    private String replyContent;
    private Long compareImageFileId;
}
