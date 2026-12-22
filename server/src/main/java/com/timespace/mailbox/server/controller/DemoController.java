package com.timespace.mailbox.server.controller;

import com.timespace.mailbox.server.common.ApiResponse;
import com.timespace.mailbox.server.config.AuthInterceptor;
import com.timespace.mailbox.server.dto.DemoAdvanceTimeRequest;
import com.timespace.mailbox.server.dto.DemoSetLocationRequest;
import com.timespace.mailbox.server.dto.DemoTriggerRequest;
import com.timespace.mailbox.server.service.DemoService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 演示沙盒接口：仅 is_demo_account = 1 的专用演示账号可用，普通账号统一返回 4030（AC-018）。
 */
@RestController
@RequestMapping("/api/demo")
@RequiredArgsConstructor
public class DemoController {

    private final DemoService demoService;

    /**
     * 扩展查询接口（不在 PRD 10.2 冻结清单内）：供 C 端演示沙盒面板读取当前时间偏移与模拟坐标，
     * 同样执行仅演示账号可用的隔离校验（AC-018）。
     */
    @GetMapping("/state")
    public ApiResponse<Map<String, Object>> state(
            @RequestAttribute(AuthInterceptor.ATTR_USER_ID) Long userId) {
        return ApiResponse.ok(demoService.state(userId));
    }

    @PostMapping("/advance-time")
    public ApiResponse<Map<String, Object>> advanceTime(
            @RequestAttribute(AuthInterceptor.ATTR_USER_ID) Long userId,
            @RequestBody DemoAdvanceTimeRequest req) {
        return ApiResponse.ok(demoService.advanceTime(userId, req));
    }

    @PostMapping("/set-location")
    public ApiResponse<Map<String, Object>> setLocation(
            @RequestAttribute(AuthInterceptor.ATTR_USER_ID) Long userId,
            @RequestBody DemoSetLocationRequest req) {
        return ApiResponse.ok(demoService.setLocation(userId, req));
    }

    @PostMapping("/trigger-blindbox")
    public ApiResponse<Map<String, Object>> triggerBlindbox(
            @RequestAttribute(AuthInterceptor.ATTR_USER_ID) Long userId,
            @RequestBody DemoTriggerRequest req) {
        return ApiResponse.ok(demoService.triggerBlindbox(userId, req == null ? null : req.getCapsuleId()));
    }

    @PostMapping("/reset")
    public ApiResponse<Map<String, Object>> reset(
            @RequestAttribute(AuthInterceptor.ATTR_USER_ID) Long userId) {
        return ApiResponse.ok(demoService.reset(userId));
    }
}
