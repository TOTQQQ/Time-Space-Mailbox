package com.timespace.mailbox.server.dto;

import lombok.Data;

@Data
public class AuthResponse {
    private Long userId;
    private String username;
    private String token;
    private Boolean isDemoAccount;
    private String birthday;
}
