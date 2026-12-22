package com.timespace.mailbox.server.service;

import com.timespace.mailbox.server.dto.LocationPayload;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 定位有效性校验（PRD 6.2）：
 * 1) 坐标系必须为 GCJ02；
 * 2) accuracy <= 50.0 米；
 * 3) locationTime 与服务端时间差 <= 60 秒；
 * 4) 演示账号已设置模拟坐标时直接采用模拟坐标，免以上校验。
 */
@Service
@RequiredArgsConstructor
public class LocationService {

    private static final double MAX_ACCURACY_METERS = 50.0;
    private static final long MAX_TIME_SKEW_MILLIS = 60_000L;

    private final DemoService demoService;

    public ResolvedLocation resolve(long userId, LocationPayload payload) {
        ResolvedLocation mockLocation = demoService.resolveMockLocation(userId);
        if (mockLocation != null) {
            return mockLocation;
        }
        if (payload == null || !payload.hasCoordinates()) {
            // 完全没有上报坐标：视为定位缺失（降级场景）
            if (payload != null && payload.anyFieldProvided()) {
                return invalid("定位信息不完整，请刷新定位后重试");
            }
            return absent();
        }
        if (payload.getCurrentLat().isNaN() || payload.getCurrentLng().isNaN()
                || Math.abs(payload.getCurrentLat()) > 90 || Math.abs(payload.getCurrentLng()) > 180) {
            return invalid("定位坐标不合法，请刷新定位后重试");
        }
        String coordinateType = payload.getCoordinateType();
        if (coordinateType == null || !"GCJ02".equalsIgnoreCase(coordinateType.trim())) {
            return invalid("定位坐标系必须为 GCJ02，请刷新定位后重试");
        }
        Double accuracy = payload.getAccuracy();
        if (accuracy == null || accuracy < 0 || accuracy > MAX_ACCURACY_METERS) {
            return invalid("当前 GPS 信号较弱，请移步空旷处重试");
        }
        Long locationTime = payload.getLocationTime();
        if (locationTime == null) {
            return invalid("缺少定位时间，请刷新定位后重试");
        }
        long nowMillis = System.currentTimeMillis();
        if (Math.abs(nowMillis - locationTime) > MAX_TIME_SKEW_MILLIS) {
            return invalid("定位信息已过期，请刷新定位后重试");
        }
        return valid(payload.getCurrentLat(), payload.getCurrentLng(), false);
    }

    public ResolvedLocation absent() {
        ResolvedLocation r = new ResolvedLocation();
        r.setState(ResolvedLocation.State.ABSENT);
        return r;
    }

    public ResolvedLocation invalid(String message) {
        ResolvedLocation r = new ResolvedLocation();
        r.setState(ResolvedLocation.State.INVALID);
        r.setError(message);
        return r;
    }

    public ResolvedLocation valid(double lat, double lng, boolean mock) {
        ResolvedLocation r = new ResolvedLocation();
        r.setState(ResolvedLocation.State.VALID);
        r.setLat(lat);
        r.setLng(lng);
        r.setMock(mock);
        return r;
    }
}
