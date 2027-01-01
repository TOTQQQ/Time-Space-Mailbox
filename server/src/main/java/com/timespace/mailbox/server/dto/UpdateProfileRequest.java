package com.timespace.mailbox.server.dto;

import lombok.Data;

/**
 * PUT /api/user/profile 请求体：字段均可为 null，表示不修改。
 */
@Data
public class UpdateProfileRequest {

    private String nickname;
    private String signature;
    /** yyyy-MM-dd，允许空字符串表示清空 */
    private String birthday;
    private Integer defaultCapsuleSkin;
    private Integer defaultLetterSkin;
    private Boolean animationEnabled;
    private Boolean remindEnabled;
}
