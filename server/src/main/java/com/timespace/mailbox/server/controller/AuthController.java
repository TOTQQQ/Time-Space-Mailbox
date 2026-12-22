package com.timespace.mailbox.server.controller;

import com.timespace.mailbox.server.common.ApiResponse;
import com.timespace.mailbox.server.dto.AuthResponse;
import com.timespace.mailbox.server.dto.LoginRequest;
import com.timespace.mailbox.server.dto.RegisterRequest;
import com.timespace.mailbox.server.service.AuthService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @PostMapping("/register")
    public ApiResponse<AuthResponse> register(@RequestBody RegisterRequest req) {
        return ApiResponse.ok(authService.register(req));
    }

    @PostMapping("/login")
    public ApiResponse<AuthResponse> login(@RequestBody LoginRequest req) {
        return ApiResponse.ok(authService.login(req));
    }
}
