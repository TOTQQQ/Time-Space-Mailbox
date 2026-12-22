package com.timespace.mailbox.server.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("media_files")
public class MediaFile {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    /** 相对存储根目录的路径，例如 1/xxxx.jpg */
    private String storagePath;

    private String mimeType;

    private Long fileSize;

    /** 0-临时未绑定(TEMP) 1-已绑定(BOUND) */
    private Integer bindStatus;

    /** 关联胶囊 ID（未绑定时为 null） */
    private Long capsuleId;

    private LocalDateTime createdAt;
}
