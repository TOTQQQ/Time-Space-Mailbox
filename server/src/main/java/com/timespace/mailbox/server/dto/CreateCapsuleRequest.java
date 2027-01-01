package com.timespace.mailbox.server.dto;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * POST /api/capsules 创建胶囊请求体（包含统一定位字段）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class CreateCapsuleRequest extends LocationPayload {

    private String clientRequestId;
    private Long parentCapsuleId;
    private String title;
    private String content;
    private Long imageFileId;
    private String moodTag;
    private Integer themeStyle;
    /** 1-固定时间 2-指定地点 3-时间+地点 4-随机盲盒 */
    private Integer unlockType;
    /** 固定时间/时空双重必填，格式 yyyy-MM-dd HH:mm:ss */
    private String unlockTime;
    private Double targetLat;
    private Double targetLng;
    private String locationName;
    private String locationAddress;
    private Integer unlockRadius;
    /** 随机盲盒必填：RANDOM_30_DAYS / RANDOM_180_DAYS / RANDOM_365_DAYS / RANDOM_BIRTHDAY */
    private String randomRangeType;

    public LocationPayload toLocationPayload() {
        LocationPayload payload = new LocationPayload();
        payload.setCurrentLat(getCurrentLat());
        payload.setCurrentLng(getCurrentLng());
        payload.setAccuracy(getAccuracy());
        payload.setLocationTime(getLocationTime());
        payload.setCoordinateType(getCoordinateType());
        return payload;
    }
}
