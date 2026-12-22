package com.timespace.mailbox.server.dto;

import lombok.Data;

/**
 * GET /api/capsules/check-ready 返回项（查询时不修改 notified_ready）。
 */
@Data
public class ReadyCapsule {
    private Long capsuleId;
    private String title;
    private Integer unlockType;
}
