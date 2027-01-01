package com.timespace.mailbox.server.dto;

import lombok.Data;

/**
 * GET /api/user/profile 与 PUT /api/user/profile 的统一返回体。
 */
@Data
public class UserProfileResponse {

    private Long userId;
    private String username;
    /** 未设置时为 null，由客户端决定展示兜底 */
    private String nickname;
    private String signature;
    /** yyyy-MM-dd */
    private String birthday;
    private Long avatarFileId;
    private Integer defaultCapsuleSkin;
    private Integer defaultLetterSkin;
    private Boolean animationEnabled;
    private Boolean remindEnabled;
    /** yyyy-MM-dd HH:mm:ss */
    private String createdAt;
    /** 加入天数：注册当天为第 1 天 */
    private Integer daysSinceJoin;
}
