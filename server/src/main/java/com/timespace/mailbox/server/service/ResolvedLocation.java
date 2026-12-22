package com.timespace.mailbox.server.service;

import lombok.Data;

/**
 * 解析后的定位结果：区分“未上报定位 / 定位非法 / 定位有效”，
 * 并在演示账号设置了模拟坐标时以模拟坐标覆盖（免精度与新鲜度校验）。
 */
@Data
public class ResolvedLocation {

    public enum State { ABSENT, INVALID, VALID }

    private State state;
    private boolean mock;
    private Double lat;
    private Double lng;
    private String error;

    public boolean isValid() {
        return state == State.VALID;
    }

    public boolean isAbsent() {
        return state == State.ABSENT;
    }

    public boolean isInvalid() {
        return state == State.INVALID;
    }
}
