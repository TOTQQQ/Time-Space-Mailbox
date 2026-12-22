package com.timespace.mailbox.server.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("demo_sessions")
public class DemoSession {

    @TableId(type = IdType.INPUT)
    private Long userId;

    private Long timeOffsetSeconds;

    private Double mockLat;

    private Double mockLng;

    private LocalDateTime updatedAt;
}
