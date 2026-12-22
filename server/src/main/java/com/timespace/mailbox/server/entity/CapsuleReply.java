package com.timespace.mailbox.server.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("capsule_replies")
public class CapsuleReply {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long capsuleId;

    private Long userId;

    private String clientRequestId;

    private String replyContent;

    private Long compareImageFileId;

    private LocalDateTime createdAt;
}
