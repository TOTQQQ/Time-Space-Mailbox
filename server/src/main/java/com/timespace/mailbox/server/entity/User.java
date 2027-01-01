package com.timespace.mailbox.server.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("users")
public class User {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String username;

    private String passwordHash;

    /** 昵称（可为空，为空时由客户端回落到 username 展示） */
    private String nickname;

    /** 个性签名（最多 50 字） */
    private String signature;

    private LocalDate birthday;

    /** 头像文件 ID（关联 media_files.id，仅本人可读） */
    private Long avatarFileId;

    /** 默认胶囊皮肤 1-81 */
    private Integer defaultCapsuleSkin;

    /** 默认信纸皮肤 1-81 */
    private Integer defaultLetterSkin;

    /** 是否开启动效：0 否 1 是 */
    private Integer animationEnabled;

    /** 是否开启提醒：0 否 1 是 */
    private Integer remindEnabled;

    /** 是否专用演示账号：0 否 1 是 */
    private Integer isDemoAccount;

    private LocalDateTime createdAt;
}
