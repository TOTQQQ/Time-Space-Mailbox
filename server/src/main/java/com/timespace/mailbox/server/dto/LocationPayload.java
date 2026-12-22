package com.timespace.mailbox.server.dto;

import lombok.Data;

/**
 * 统一定位上报结构（PRD 6.2）：
 * { currentLat, currentLng, accuracy, locationTime, coordinateType }
 */
@Data
public class LocationPayload {
    private Double currentLat;
    private Double currentLng;
    private Double accuracy;
    /** 定位时间，毫秒时间戳 */
    private Long locationTime;
    /** 坐标系，必须为 GCJ02 */
    private String coordinateType;

    /** 是否携带了坐标（用于区分“未上报定位”与“上报了非法定位”）。 */
    public boolean hasCoordinates() {
        return currentLat != null && currentLng != null;
    }

    public boolean anyFieldProvided() {
        return currentLat != null || currentLng != null || accuracy != null
                || locationTime != null || (coordinateType != null && !coordinateType.isEmpty());
    }
}
