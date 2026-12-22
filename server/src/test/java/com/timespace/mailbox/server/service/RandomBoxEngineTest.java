package com.timespace.mailbox.server.service;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 随机盲盒引擎规则自测（对应 PRD 6.3）。
 */
class RandomBoxEngineTest {

    private final RandomBoxEngine engine = new RandomBoxEngine();

    @Test
    void dayRangeIsWithinNextOneToNDaysAndTimeWindow() {
        LocalDate base = LocalDate.of(2026, 12, 22);
        for (int i = 0; i < 2000; i++) {
            LocalDateTime time = engine.computeUnlockTime(base, RandomBoxEngine.RANGE_30, null);
            LocalDate day = time.toLocalDate();
            assertFalse(day.isBefore(base.plusDays(1)));
            assertFalse(day.isAfter(base.plusDays(30)));
            assertTrue(!time.toLocalTime().isBefore(java.time.LocalTime.of(8, 0)));
            assertTrue(!time.toLocalTime().isAfter(java.time.LocalTime.of(22, 0)));
            assertEquals(0, time.getSecond());
        }
    }

    @Test
    void range180And365AreBounded() {
        LocalDate base = LocalDate.of(2026, 12, 22);
        for (int i = 0; i < 2000; i++) {
            LocalDate day180 = engine.computeUnlockTime(base, RandomBoxEngine.RANGE_180, null).toLocalDate();
            assertTrue(!day180.isBefore(base.plusDays(1)) && !day180.isAfter(base.plusDays(180)));
            LocalDate day365 = engine.computeUnlockTime(base, RandomBoxEngine.RANGE_365, null).toLocalDate();
            assertTrue(!day365.isBefore(base.plusDays(1)) && !day365.isAfter(base.plusDays(365)));
        }
    }

    @Test
    void birthdayOnFeb29FallsBackToFeb28InNonLeapYears() {
        LocalDate base = LocalDate.of(2026, 3, 1);
        LocalDate birthday = LocalDate.of(2000, 2, 29);
        for (int i = 0; i < 500; i++) {
            LocalDateTime time = engine.computeUnlockTime(base, RandomBoxEngine.RANGE_BIRTHDAY, birthday);
            LocalDate day = time.toLocalDate();
            // 2026-03-01 之后的三个生日：2027-02-28、2028-02-29、2029-02-28
            if (day.getYear() == 2027 || day.getYear() == 2029) {
                assertEquals(2, day.getMonthValue());
                assertEquals(28, day.getDayOfMonth());
            } else if (day.getYear() == 2028) {
                assertEquals(2, day.getMonthValue());
                assertEquals(29, day.getDayOfMonth());
            } else {
                throw new AssertionError("非预期生日日期: " + day);
            }
        }
    }

    @Test
    void birthdayCandidatesAreStrictlyAfterBaseDate() {
        LocalDate base = LocalDate.of(2026, 12, 22);
        LocalDateTime time = engine.computeUnlockTime(base, RandomBoxEngine.RANGE_BIRTHDAY, LocalDate.of(2000, 6, 1));
        assertNotNull(time);
        // 接下来三个生日：2027-06-01、2028-06-01、2029-06-01
        assertTrue(time.getYear() >= 2027 && time.getYear() <= 2029);
        assertEquals(6, time.getMonthValue());
        assertEquals(1, time.getDayOfMonth());
    }
}
