package com.timespace.mailbox.server.controller;

import com.timespace.mailbox.server.common.ApiResponse;
import com.timespace.mailbox.server.config.AuthInterceptor;
import com.timespace.mailbox.server.dto.BirthdayRequest;
import com.timespace.mailbox.server.dto.ChangePasswordRequest;
import com.timespace.mailbox.server.dto.UpdateProfileRequest;
import com.timespace.mailbox.server.dto.UserProfileResponse;
import com.timespace.mailbox.server.service.AuthService;
import com.timespace.mailbox.server.service.UserProfileService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/user")
@RequiredArgsConstructor
public class UserController {

    private final AuthService authService;
    private final UserProfileService userProfileService;

    @PutMapping("/birthday")
    public ApiResponse<Map<String, Object>> updateBirthday(
            @RequestAttribute(AuthInterceptor.ATTR_USER_ID) Long userId,
            @RequestBody BirthdayRequest req) {
        return ApiResponse.ok(authService.updateBirthday(userId, req));
    }

    @GetMapping("/profile")
    public ApiResponse<UserProfileResponse> profile(
            @RequestAttribute(AuthInterceptor.ATTR_USER_ID) Long userId) {
        return ApiResponse.ok(userProfileService.profile(userId));
    }

    @PutMapping("/profile")
    public ApiResponse<UserProfileResponse> updateProfile(
            @RequestAttribute(AuthInterceptor.ATTR_USER_ID) Long userId,
            @RequestBody UpdateProfileRequest req) {
        return ApiResponse.ok(userProfileService.updateProfile(userId, req));
    }

    /** 头像上传：图片类型/大小限制与胶囊配图一致；读取复用 GET /api/files/{fileId}（仅本人可读）。 */
    @PostMapping(value = "/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<Map<String, Object>> uploadAvatar(
            @RequestAttribute(AuthInterceptor.ATTR_USER_ID) Long userId,
            @RequestParam("file") MultipartFile file) {
        return ApiResponse.ok(userProfileService.uploadAvatar(userId, file));
    }

    @PutMapping("/password")
    public ApiResponse<Map<String, Object>> changePassword(
            @RequestAttribute(AuthInterceptor.ATTR_USER_ID) Long userId,
            @RequestBody ChangePasswordRequest req) {
        userProfileService.changePassword(userId, req);
        return ApiResponse.ok(new LinkedHashMap<>());
    }
}
