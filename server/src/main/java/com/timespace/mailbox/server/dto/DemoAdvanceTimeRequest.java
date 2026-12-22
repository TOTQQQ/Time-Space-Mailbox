package com.timespace.mailbox.server.dto;

import lombok.Data;

@Data
public class DemoAdvanceTimeRequest {
    /** 在当前演示时间基础上增加（可为负）的秒数 */
    private Long addSeconds;
    /** 目标演示时间：yyyy-MM-dd HH:mm:ss 或毫秒/秒时间戳字符串（与 addSeconds 二选一） */
    private String targetTime;
}
