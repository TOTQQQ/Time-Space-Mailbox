package com.timespace.mailbox.server.service;

import com.timespace.mailbox.server.common.BizException;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Year;
import java.util.ArrayList;
import java.util.List;

/**
 * 随机盲盒引擎（PRD 6.3）：
 * - 30/180/365 天：从创建次日起 [D+1, D+N] 内均匀随机选一天；
 * - 生日盲盒：从接下来的 3 个生日中随机选 1 个，2 月 29 日生日在非闰年按 2 月 28 日处理；
 * - 所有盲盒在选中日期 08:00 ~ 22:00 之间随机取整分时刻。
 */
@Component
public class RandomBoxEngine {

    public static final String RANGE_30 = "RANDOM_30_DAYS";
    public static final String RANGE_180 = "RANDOM_180_DAYS";
    public static final String RANGE_365 = "RANDOM_365_DAYS";
    public static final String RANGE_BIRTHDAY = "RANDOM_BIRTHDAY";

    private static final int MINUTES_FROM_8_TO_22 = 14 * 60;

    private final SecureRandom random = new SecureRandom();

    public boolean isSupportedRange(String rangeType) {
        return RANGE_30.equals(rangeType) || RANGE_180.equals(rangeType)
                || RANGE_365.equals(rangeType) || RANGE_BIRTHDAY.equals(rangeType);
    }

    public LocalDateTime computeUnlockTime(LocalDate baseDate, String rangeType, LocalDate birthday) {
        if (rangeType == null || !isSupportedRange(rangeType)) {
            throw new BizException(4001, "随机盲盒范围不合法");
        }
        LocalDate day;
        if (RANGE_BIRTHDAY.equals(rangeType)) {
            if (birthday == null) {
                throw new BizException(4001, "请先在“我的”中设置生日后再创建生日盲盒");
            }
            List<LocalDate> candidates = nextBirthdays(baseDate, birthday, 3);
            day = candidates.get(random.nextInt(candidates.size()));
        } else {
            int days = switch (rangeType) {
                case RANGE_30 -> 30;
                case RANGE_180 -> 180;
                case RANGE_365 -> 365;
                default -> throw new BizException(4001, "随机盲盒范围不合法");
            };
            // [D+1, D+N] 闭区间均匀随机
            day = baseDate.plusDays(1L + random.nextInt(days));
        }
        int minuteOfDay = 8 * 60 + random.nextInt(MINUTES_FROM_8_TO_22 + 1);
        return day.atStartOfDay().plusMinutes(minuteOfDay);
    }

    /** 从 baseDate 之后的接下来 count 个生日（2/29 非闰年按 2/28）。 */
    private List<LocalDate> nextBirthdays(LocalDate baseDate, LocalDate birthday, int count) {
        List<LocalDate> result = new ArrayList<>();
        int year = baseDate.getYear();
        while (result.size() < count) {
            LocalDate occurrence = birthdayInYear(birthday, year);
            if (occurrence.isAfter(baseDate)) {
                result.add(occurrence);
            }
            year++;
        }
        return result;
    }

    private LocalDate birthdayInYear(LocalDate birthday, int year) {
        int month = birthday.getMonthValue();
        int day = birthday.getDayOfMonth();
        if (month == 2 && day == 29 && !Year.isLeap(year)) {
            return LocalDate.of(year, 2, 28);
        }
        return LocalDate.of(year, month, day);
    }
}
