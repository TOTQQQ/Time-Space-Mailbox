package com.timespace.mailbox.server.common;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

/**
 * 时间工具：统一使用北京时间（Asia/Shanghai），对外时间格式统一为 yyyy-MM-dd HH:mm:ss。
 */
public final class TimeUtil {

    public static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    public static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    public static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private TimeUtil() {
    }

    /** 真实当前时间（北京时间，精确到秒）。 */
    public static LocalDateTime now() {
        return LocalDateTime.now(ZONE).withNano(0);
    }

    public static String format(LocalDateTime value) {
        return value == null ? null : DATE_TIME.format(value);
    }

    public static String formatDate(LocalDate value) {
        return value == null ? null : DATE.format(value);
    }

    /** 解析 yyyy-MM-dd HH:mm:ss（兼容 ISO_LOCAL_DATE_TIME，如 2026-12-20T10:00:00）。 */
    public static LocalDateTime parseDateTime(String raw, String fieldLabel) {
        if (raw == null || raw.trim().isEmpty()) {
            throw new BizException(4001, fieldLabel + "不能为空");
        }
        String text = raw.trim();
        try {
            return LocalDateTime.parse(text, DATE_TIME).withNano(0);
        } catch (DateTimeParseException ignored) {
            try {
                return LocalDateTime.parse(text, DateTimeFormatter.ISO_LOCAL_DATE_TIME).withNano(0);
            } catch (DateTimeParseException e) {
                throw new BizException(4001, fieldLabel + "格式应为 yyyy-MM-dd HH:mm:ss");
            }
        }
    }

    public static LocalDate parseDate(String raw, String fieldLabel) {
        if (raw == null || raw.trim().isEmpty()) {
            throw new BizException(4001, fieldLabel + "不能为空");
        }
        try {
            return LocalDate.parse(raw.trim(), DATE);
        } catch (DateTimeParseException e) {
            throw new BizException(4001, fieldLabel + "格式应为 yyyy-MM-dd");
        }
    }

    public static long toEpochMillis(LocalDateTime value) {
        return value.atZone(ZONE).toInstant().toEpochMilli();
    }

    public static LocalDateTime fromEpochMillis(long millis) {
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), ZONE).withNano(0);
    }
}
