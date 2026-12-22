package com.timespace.mailbox.server.controller;

import com.timespace.mailbox.server.common.ApiResponse;
import com.timespace.mailbox.server.config.AuthInterceptor;
import com.timespace.mailbox.server.dto.CapsuleDetail;
import com.timespace.mailbox.server.dto.CapsuleSummary;
import com.timespace.mailbox.server.dto.CreateCapsuleRequest;
import com.timespace.mailbox.server.dto.CreateReplyRequest;
import com.timespace.mailbox.server.dto.LocationPayload;
import com.timespace.mailbox.server.dto.PageResult;
import com.timespace.mailbox.server.dto.ReadyCapsule;
import com.timespace.mailbox.server.dto.ReplyItem;
import com.timespace.mailbox.server.dto.TimelineGroup;
import com.timespace.mailbox.server.service.CapsuleService;
import com.timespace.mailbox.server.service.ReplyService;
import com.timespace.mailbox.server.service.TimelineService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 胶囊 / 回信 / 时光轴 / 通知巡检 接口（PRD 10.2）。
 */
@RestController
@RequestMapping("/api/capsules")
@RequiredArgsConstructor
public class CapsuleController {

    private final CapsuleService capsuleService;
    private final ReplyService replyService;
    private final TimelineService timelineService;

    @GetMapping
    public ApiResponse<PageResult> list(
            @RequestAttribute(AuthInterceptor.ATTR_USER_ID) Long userId,
            @RequestParam(required = false, defaultValue = "ALL") String filter,
            @RequestParam(required = false) Double currentLat,
            @RequestParam(required = false) Double currentLng,
            @RequestParam(required = false) Double accuracy,
            @RequestParam(required = false) Long locationTime,
            @RequestParam(required = false) String coordinateType,
            @RequestParam(required = false, defaultValue = "1") int page,
            @RequestParam(required = false, defaultValue = "20") int size) {
        LocationPayload location = location(currentLat, currentLng, accuracy, locationTime, coordinateType);
        return ApiResponse.ok(capsuleService.list(userId, filter, location, page, size));
    }

    @PostMapping
    public ApiResponse<CapsuleSummary> create(
            @RequestAttribute(AuthInterceptor.ATTR_USER_ID) Long userId,
            @RequestBody CreateCapsuleRequest req) {
        return ApiResponse.ok(capsuleService.create(userId, req));
    }

    @GetMapping("/timeline")
    public ApiResponse<List<TimelineGroup>> timeline(
            @RequestAttribute(AuthInterceptor.ATTR_USER_ID) Long userId,
            @RequestParam(required = false, defaultValue = "1") int page,
            @RequestParam(required = false, defaultValue = "20") int size) {
        return ApiResponse.ok(timelineService.timeline(userId, page, size));
    }

    @GetMapping("/check-ready")
    public ApiResponse<List<ReadyCapsule>> checkReady(
            @RequestAttribute(AuthInterceptor.ATTR_USER_ID) Long userId,
            @RequestParam(required = false) Double currentLat,
            @RequestParam(required = false) Double currentLng,
            @RequestParam(required = false) Double accuracy,
            @RequestParam(required = false) Long locationTime,
            @RequestParam(required = false) String coordinateType) {
        LocationPayload location = location(currentLat, currentLng, accuracy, locationTime, coordinateType);
        return ApiResponse.ok(capsuleService.checkReady(userId, location));
    }

    @GetMapping("/{id}")
    public ApiResponse<CapsuleDetail> detail(
            @RequestAttribute(AuthInterceptor.ATTR_USER_ID) Long userId,
            @PathVariable long id,
            @RequestParam(required = false) Double currentLat,
            @RequestParam(required = false) Double currentLng,
            @RequestParam(required = false) Double accuracy,
            @RequestParam(required = false) Long locationTime,
            @RequestParam(required = false) String coordinateType) {
        LocationPayload location = location(currentLat, currentLng, accuracy, locationTime, coordinateType);
        return ApiResponse.ok(capsuleService.detail(userId, id, location));
    }

    @PostMapping("/{id}/unlock")
    public ApiResponse<CapsuleDetail> unlock(
            @RequestAttribute(AuthInterceptor.ATTR_USER_ID) Long userId,
            @PathVariable long id,
            @RequestBody(required = false) LocationPayload payload) {
        return ApiResponse.ok(capsuleService.unlock(userId, id, payload));
    }

    @PostMapping("/{id}/location-ping")
    public ApiResponse<Map<String, Object>> locationPing(
            @RequestAttribute(AuthInterceptor.ATTR_USER_ID) Long userId,
            @PathVariable long id,
            @RequestBody LocationPayload payload) {
        return ApiResponse.ok(capsuleService.locationPing(userId, id, payload));
    }

    @PostMapping("/{id}/notification-ack")
    public ApiResponse<Object> notificationAck(
            @RequestAttribute(AuthInterceptor.ATTR_USER_ID) Long userId,
            @PathVariable long id) {
        capsuleService.ackNotification(userId, id);
        return ApiResponse.ok(null);
    }

    @PostMapping("/{id}/replies")
    public ApiResponse<ReplyItem> reply(
            @RequestAttribute(AuthInterceptor.ATTR_USER_ID) Long userId,
            @PathVariable long id,
            @RequestBody CreateReplyRequest req) {
        return ApiResponse.ok(replyService.post(userId, id, req));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Object> delete(
            @RequestAttribute(AuthInterceptor.ATTR_USER_ID) Long userId,
            @PathVariable long id) {
        capsuleService.delete(userId, id);
        return ApiResponse.ok(null);
    }

    private static LocationPayload location(Double currentLat, Double currentLng, Double accuracy,
                                            Long locationTime, String coordinateType) {
        LocationPayload payload = new LocationPayload();
        payload.setCurrentLat(currentLat);
        payload.setCurrentLng(currentLng);
        payload.setAccuracy(accuracy);
        payload.setLocationTime(locationTime);
        payload.setCoordinateType(coordinateType);
        return payload;
    }
}
