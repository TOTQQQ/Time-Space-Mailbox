package com.timespace.mailbox.server.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.timespace.mailbox.server.common.BizException;
import com.timespace.mailbox.server.common.TimeUtil;
import com.timespace.mailbox.server.dto.DemoAdvanceTimeRequest;
import com.timespace.mailbox.server.dto.DemoSetLocationRequest;
import com.timespace.mailbox.server.entity.Capsule;
import com.timespace.mailbox.server.entity.CapsuleReply;
import com.timespace.mailbox.server.entity.DemoSession;
import com.timespace.mailbox.server.entity.User;
import com.timespace.mailbox.server.mapper.CapsuleMapper;
import com.timespace.mailbox.server.mapper.CapsuleReplyMapper;
import com.timespace.mailbox.server.mapper.DemoSessionMapper;
import com.timespace.mailbox.server.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * 演示沙盒服务（仅 is_demo_account = 1 的专用演示账号可用）：
 * 时间偏移、模拟坐标、盲盒一键到期、一键重置（含预置演示胶囊恢复）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DemoService {

    public static final String DEMO_USERNAME = "demo";
    public static final String DEMO_PASSWORD = "demo123456";

    private final UserMapper userMapper;
    private final DemoSessionMapper demoSessionMapper;
    private final CapsuleMapper capsuleMapper;
    private final CapsuleReplyMapper capsuleReplyMapper;
    private final FileService fileService;
    private final RandomBoxEngine randomBoxEngine;
    private final PasswordEncoder passwordEncoder;

    // ------------------------------------------------------------------ 时间与身份

    public LocalDateTime realNow() {
        return TimeUtil.now();
    }

    public boolean isDemoUser(long userId) {
        User user = userMapper.selectById(userId);
        return user != null && user.getIsDemoAccount() != null && user.getIsDemoAccount() == 1;
    }

    public void requireDemo(long userId) {
        if (!isDemoUser(userId)) {
            throw new BizException(4030, "仅专用演示账号可使用演示沙盒功能");
        }
    }

    /** 服务端业务时间：普通账号为真实北京时间，演示账号为 真实时间 + time_offset_seconds。 */
    public LocalDateTime effectiveNow(long userId) {
        LocalDateTime now = realNow();
        if (!isDemoUser(userId)) {
            return now;
        }
        DemoSession session = demoSessionMapper.selectById(userId);
        if (session == null || session.getTimeOffsetSeconds() == null || session.getTimeOffsetSeconds() == 0) {
            return now;
        }
        return now.plusSeconds(session.getTimeOffsetSeconds()).withNano(0);
    }

    /** 演示账号已设置模拟坐标时返回有效定位，否则返回 null（回落到客户端真实定位校验）。 */
    public ResolvedLocation resolveMockLocation(long userId) {
        if (!isDemoUser(userId)) {
            return null;
        }
        DemoSession session = demoSessionMapper.selectById(userId);
        if (session == null || session.getMockLat() == null || session.getMockLng() == null) {
            return null;
        }
        ResolvedLocation location = new ResolvedLocation();
        location.setState(ResolvedLocation.State.VALID);
        location.setMock(true);
        location.setLat(session.getMockLat());
        location.setLng(session.getMockLng());
        return location;
    }

    public DemoSession getSession(long userId) {
        DemoSession session = demoSessionMapper.selectById(userId);
        if (session == null) {
            session = new DemoSession();
            session.setUserId(userId);
            session.setTimeOffsetSeconds(0L);
            session.setMockLat(null);
            session.setMockLng(null);
            session.setUpdatedAt(realNow());
            demoSessionMapper.insert(session);
        }
        return session;
    }

    // ------------------------------------------------------------------ 沙盒接口

    public Map<String, Object> state(long userId) {
        requireDemo(userId);
        DemoSession session = getSession(userId);
        long offset = session.getTimeOffsetSeconds() == null ? 0 : session.getTimeOffsetSeconds();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("timeOffsetSeconds", offset);
        data.put("currentDemoTime", TimeUtil.format(realNow().plusSeconds(offset).withNano(0)));
        data.put("mockLat", session.getMockLat());
        data.put("mockLng", session.getMockLng());
        return data;
    }

    public Map<String, Object> advanceTime(long userId, DemoAdvanceTimeRequest req) {
        requireDemo(userId);
        boolean hasAdd = req != null && req.getAddSeconds() != null;
        boolean hasTarget = req != null && req.getTargetTime() != null && !req.getTargetTime().isBlank();
        if (!hasAdd && !hasTarget) {
            throw new BizException(4001, "请提供 addSeconds 或 targetTime");
        }
        DemoSession session = getSession(userId);
        long baseOffset = session.getTimeOffsetSeconds() == null ? 0 : session.getTimeOffsetSeconds();
        LocalDateTime realNow = realNow();
        long newOffset;
        if (hasAdd) {
            newOffset = baseOffset + req.getAddSeconds();
        } else {
            LocalDateTime target = parseTargetTime(req.getTargetTime());
            newOffset = Duration.between(realNow, target).getSeconds();
        }
        demoSessionMapper.update(null, new LambdaUpdateWrapper<DemoSession>()
                .eq(DemoSession::getUserId, userId)
                .set(DemoSession::getTimeOffsetSeconds, newOffset)
                .set(DemoSession::getUpdatedAt, realNow));
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("currentDemoTime", TimeUtil.format(realNow.plusSeconds(newOffset).withNano(0)));
        data.put("timeOffsetSeconds", newOffset);
        return data;
    }

    public Map<String, Object> setLocation(long userId, DemoSetLocationRequest req) {
        requireDemo(userId);
        if (req == null || req.getMockLat() == null || req.getMockLng() == null) {
            throw new BizException(4001, "请提供 mockLat 与 mockLng");
        }
        if (req.getMockLat().isNaN() || req.getMockLng().isNaN()
                || Math.abs(req.getMockLat()) > 90 || Math.abs(req.getMockLng()) > 180) {
            throw new BizException(4001, "模拟坐标不合法");
        }
        getSession(userId);
        demoSessionMapper.update(null, new LambdaUpdateWrapper<DemoSession>()
                .eq(DemoSession::getUserId, userId)
                .set(DemoSession::getMockLat, req.getMockLat())
                .set(DemoSession::getMockLng, req.getMockLng())
                .set(DemoSession::getUpdatedAt, realNow()));
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("mockLat", req.getMockLat());
        data.put("mockLng", req.getMockLng());
        return data;
    }

    public Map<String, Object> triggerBlindbox(long userId, Long capsuleId) {
        requireDemo(userId);
        if (capsuleId == null) {
            throw new BizException(4001, "请提供 capsuleId");
        }
        Capsule capsule = capsuleMapper.selectById(capsuleId);
        if (capsule == null) {
            throw new BizException(4040, "胶囊不存在或已销毁");
        }
        if (!Objects.equals(capsule.getUserId(), userId)) {
            throw new BizException(4030, "无权操作该胶囊");
        }
        if (capsule.getUnlockType() == null || capsule.getUnlockType() != 4) {
            throw new BizException(4001, "仅随机盲盒支持一键到期");
        }
        LocalDateTime demoNow = effectiveNow(userId);
        boolean sealed = capsule.getStatus() == null || capsule.getStatus() == 0;
        if (sealed && (capsule.getUnlockTime() == null || capsule.getUnlockTime().isAfter(demoNow))) {
            capsuleMapper.update(null, new LambdaUpdateWrapper<Capsule>()
                    .eq(Capsule::getId, capsuleId)
                    .eq(Capsule::getUserId, userId)
                    .set(Capsule::getUnlockTime, demoNow));
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("capsuleId", capsuleId);
        data.put("statusReady", true);
        return data;
    }

    @Transactional
    public Map<String, Object> reset(long userId) {
        requireDemo(userId);
        capsuleReplyMapper.delete(new LambdaQueryWrapper<CapsuleReply>().eq(CapsuleReply::getUserId, userId));
        capsuleMapper.delete(new LambdaQueryWrapper<Capsule>().eq(Capsule::getUserId, userId));
        fileService.deleteAllFilesOfUser(userId);
        getSession(userId);
        demoSessionMapper.update(null, new LambdaUpdateWrapper<DemoSession>()
                .eq(DemoSession::getUserId, userId)
                .set(DemoSession::getTimeOffsetSeconds, 0L)
                .set(DemoSession::getMockLat, null)
                .set(DemoSession::getMockLng, null)
                .set(DemoSession::getUpdatedAt, realNow()));
        seedPresets(userId, realNow());
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("currentDemoTime", TimeUtil.format(realNow()));
        return data;
    }

    // ------------------------------------------------------------------ 初始化与预置数据

    /** 启动时确保专用演示账号、演示会话与预置胶囊存在。 */
    @Transactional
    public void ensureInitialized() {
        User demo = userMapper.selectOne(new LambdaQueryWrapper<User>()
                .eq(User::getUsername, DEMO_USERNAME));
        if (demo == null) {
            demo = new User();
            demo.setUsername(DEMO_USERNAME);
            demo.setPasswordHash(passwordEncoder.encode(DEMO_PASSWORD));
            demo.setBirthday(LocalDate.of(2000, 2, 29));
            demo.setIsDemoAccount(1);
            demo.setCreatedAt(realNow());
            userMapper.insert(demo);
            log.info("已创建专用演示账号 {} / {}", DEMO_USERNAME, DEMO_PASSWORD);
        } else if (demo.getIsDemoAccount() == null || demo.getIsDemoAccount() != 1) {
            demo.setIsDemoAccount(1);
            userMapper.updateById(demo);
        }
        if (demoSessionMapper.selectById(demo.getId()) == null) {
            getSession(demo.getId());
        }
        Long count = capsuleMapper.selectCount(new LambdaQueryWrapper<Capsule>()
                .eq(Capsule::getUserId, demo.getId()));
        if (count == null || count == 0) {
            seedPresets(demo.getId(), realNow());
        }
    }

    /**
     * 预置演示数据：
     * A/B 两封已开启历史胶囊（含回信，跨年份用于成长时光轴）；
     * C 固定时间封印中；D 时空双重封印中（学校图书馆）；E 随机盲盒封印中。
     */
    private void seedPresets(long userId, LocalDateTime now) {
        // A. 已开启历史胶囊（封存于约一年前，跨年份展示）
        LocalDateTime createdA = now.minusDays(400).withHour(22).withMinute(30).withSecond(0).withNano(0);
        LocalDateTime unlockA = createdA.plusDays(5).withHour(9).withMinute(0).withSecond(0).withNano(0);
        LocalDateTime unlockedA = unlockA.plusMinutes(3);
        Capsule a = savePreset(userId, "写给新年的自己",
                "新的一年，希望你能更勇敢一点。不必急着抵达终点，把每一步都走稳，就已经很好。",
                "期许", 1, 1, null, unlockA, null, null, null, 300, 1, 1, createdA, unlockedA, 1);
        saveReply(userId, a.getId(), "新年的第一封信，读起来依然温暖。这一年，我学会了慢慢来。",
                unlockedA.plusMinutes(10));

        // B. 已开启历史胶囊（当年）
        LocalDateTime createdB = now.minusDays(130).withHour(20).withMinute(0).withSecond(0).withNano(0);
        LocalDateTime unlockB = now.minusDays(40).withHour(9).withMinute(0).withSecond(0).withNano(0);
        LocalDateTime unlockedB = unlockB.plusMinutes(5);
        Capsule b = savePreset(userId, "写给毕业时的自己",
                "如果现在的生活和你想象的不一样，也请别急着否定自己——你走过的每一步，都算数。",
                "秘密", 2, 1, null, unlockB, null, null, null, 300, 1, 1, createdB, unlockedB, 1);
        saveReply(userId, b.getId(), "今天终于拆开了这封信。毕业设计熬过的夜，现在想起来都是值得的。",
                unlockedB.plusMinutes(20));

        // C. 固定时间胶囊（封印中，可配合时间快进演示）
        savePreset(userId, "写给明天的自己",
                "明天的你，会感谢今天没有放弃的自己。",
                "期许", 3, 1, null, now.plusDays(1), null, null, null, 300, 1, 0, now, null, 0);

        // D. 时空双重胶囊（封印中：10 分钟后 + 学校图书馆正门 300 米）
        savePreset(userId, "回到图书馆的那天",
                "等你再次走回图书馆正门，再读这段话。",
                "怀念", 2, 3, null, now.plusMinutes(10),
                30.123456, 120.123456, "学校图书馆正门", 300, 1, 0, now, null, 0);

        // E. 随机盲盒（封印中，可配合“盲盒一键到期”演示）
        LocalDateTime blindTime = randomBoxEngine.computeUnlockTime(now.toLocalDate(),
                RandomBoxEngine.RANGE_30, null);
        savePreset(userId, "普通日子的小惊喜",
                "这是一封由缘分决定开启日期的盲盒信件。",
                "秘密", 2, 4, RandomBoxEngine.RANGE_30, blindTime,
                null, null, null, 300, 1, 0, now, null, 0);
    }

    private Capsule savePreset(long userId, String title, String content, String moodTag, int themeStyle,
                               int unlockType, String randomRangeType, LocalDateTime unlockTime,
                               Double targetLat, Double targetLng, String locationName, int unlockRadius,
                               int hasLeft, int status, LocalDateTime createdAt, LocalDateTime unlockedAt,
                               int notifiedReady) {
        Capsule capsule = new Capsule();
        capsule.setUserId(userId);
        capsule.setParentCapsuleId(null);
        capsule.setClientRequestId("preset-" + UUID.randomUUID());
        capsule.setTitle(title);
        capsule.setContent(content);
        capsule.setImageFileId(null);
        capsule.setMoodTag(moodTag);
        capsule.setThemeStyle(themeStyle);
        capsule.setUnlockType(unlockType);
        capsule.setRandomRangeType(randomRangeType);
        capsule.setUnlockTime(unlockTime);
        capsule.setTargetLat(targetLat);
        capsule.setTargetLng(targetLng);
        capsule.setLocationName(locationName);
        capsule.setUnlockRadius(unlockRadius);
        capsule.setHasLeftSinceCreate(hasLeft);
        capsule.setStatus(status);
        capsule.setNotifiedReady(notifiedReady);
        capsule.setCreatedAt(createdAt);
        capsule.setUnlockedAt(unlockedAt);
        capsuleMapper.insert(capsule);
        return capsule;
    }

    private void saveReply(long userId, long capsuleId, String content, LocalDateTime createdAt) {
        CapsuleReply reply = new CapsuleReply();
        reply.setCapsuleId(capsuleId);
        reply.setUserId(userId);
        reply.setClientRequestId("preset-reply-" + UUID.randomUUID());
        reply.setReplyContent(content);
        reply.setCompareImageFileId(null);
        reply.setCreatedAt(createdAt);
        capsuleReplyMapper.insert(reply);
    }

    private LocalDateTime parseTargetTime(String raw) {
        String text = raw.trim();
        try {
            if (text.matches("\\d{12,}")) {
                return TimeUtil.fromEpochMillis(Long.parseLong(text));
            }
            if (text.matches("\\d{10}")) {
                return LocalDateTime.ofInstant(Instant.ofEpochSecond(Long.parseLong(text)), TimeUtil.ZONE)
                        .withNano(0);
            }
        } catch (NumberFormatException ignored) {
            // 继续按日期时间字符串解析
        }
        return TimeUtil.parseDateTime(text, "targetTime");
    }
}
