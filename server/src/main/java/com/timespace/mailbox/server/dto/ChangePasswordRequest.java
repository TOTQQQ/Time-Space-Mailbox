package com.timespace.mailbox.server.dto;

import lombok.Data;

/**
 * PUT /api/user/password 请求体。
 */
@Data
public class ChangePasswordRequest {

    private String oldPassword;
    private String newPassword;
}
