package com.timespace.mailbox.server.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.timespace.mailbox.server.common.BizException;
import com.timespace.mailbox.server.common.TimeUtil;
import com.timespace.mailbox.server.dto.CapsuleDetail;
import com.timespace.mailbox.server.dto.CapsuleSummary;
import com.timespace.mailbox.server.dto.CreateCapsuleRequest;
import com.timespace.mailbox.server.dto.LocationPayload;
import com.timespace.mailbox.server.dto.PageResult;
import com.timespace.mailbox.server.dto.ReadyCapsule;
import com.timespace.mailbox.server.dto.ReplyItem;
import com.timespace.mailbox.server.entity.Capsule;
import com.timespace.mailbox.server.entity.CapsuleReply;
import com.timespace.mailbox.server.entity.User;
import com.timespace.mailbox.server.mapper.CapsuleMapper;
import com.timespace.mailbox.server.mapper.CapsuleReplyMapper;
import com.timespace.mailbox.server.mapper.UserMapper;
import com.timespace.mailbox.server.util.GeoUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 胶囊核心业务：创建、列表、详情、原子拆封、地点离开感知、到期巡检、ACK、销毁。
 */
@Service
@RequiredArgsConstructor
public class CapsuleService {

    private final CapsuleMapper capsuleMapper;
    private final CapsuleReplyMapper replyMapper;
    private final UserMapper userMapper;
    private final DemoService demoService;
    private final LocationService locationService;
    private final CapsuleEvaluator evaluator;
    private final RandomBoxEngine randomBoxEngine;
    private final FileService fileService;

    // ------------------------------------------------------------------ 列表

    @Transactional
    public PageResult list(long userId, String filterRaw, LocationPayload locPayload, int page, int size) {
        String filter = filterRaw == null || filterRaw.isBlank() ? "ALL" : filterRaw.trim().toUpperCase();
        if (!Set.of("ALL", "SEALED", "READY", "UNLOCKED").contains(filter)) {
            throw new BizException(4001, "筛选条件不合法");
        }
        int p = Math.max(page, 1);
        int s = size <= 0 ? 20 : Math.min(size, 100);
        LocalDateTime now = demoService.effectiveNow(userId);
        ResolvedLocation loc = locationService.resolve(userId, locPayload);

        List<Capsule> all = capsuleMapper.selectList(new LambdaQueryWrapper<Capsule>()
                .eq(Capsule::getUserId, userId)
                .orderByDesc(Capsule::getCreatedAt)
                .orderByDesc(Capsule::getId));

        long sealedCount = 0;
        long readyCount = 0;
        long unlockedCount = 0;
        List<Capsule> matched = new ArrayList<>();
        for (Capsule c : all) {
            // 兜底：客户端未调用 location-ping 时，任何带有效定位的读取（列表）也记录“已离开创建时范围”
            markLeftIfNeeded(c, loc, userId);
            CapsuleEvaluator.Evaluation ev = evaluator.evaluate(c, loc, now);
            boolean unlocked = c.getStatus() != null && c.getStatus() == 1;
            boolean ready = !unlocked && ev.isCanOpen();
            if (unlocked) {
                unlockedCount++;
            } else if (ready) {
                readyCount++;
            } else {
                sealedCount++;
            }
            boolean keep = switch (filter) {
                case "SEALED" -> !unlocked && !ready;
                case "READY" -> ready;
                case "UNLOCKED" -> unlocked;
                default -> true;
            };
            if (keep) {
                matched.add(c);
            }
        }

        int total = matched.size();
        int from = (int) Math.min((long) (p - 1) * s, total);
        int to = Math.min(from + s, total);
        List<CapsuleSummary> records = new ArrayList<>();
        for (Capsule c : matched.subList(from, to)) {
            CapsuleEvaluator.Evaluation ev = evaluator.evaluate(c, loc, now);
            records.add(toSummary(c, ev, countReplies(c.getId())));
        }

        PageResult result = new PageResult();
        result.setTotal((long) total);
        result.setPage(p);
        result.setSize(s);
        result.setSealedCount(sealedCount);
        result.setReadyCount(readyCount);
        result.setUnlockedCount(unlockedCount);
        result.setRecords(records);
        return result;
    }

    // ------------------------------------------------------------------ 创建

    @Transactional
    public CapsuleSummary create(long userId, CreateCapsuleRequest req) {
        if (req == null) {
            throw new BizException(4001, "请求体不能为空");
        }
        String clientRequestId = req.getClientRequestId() == null ? "" : req.getClientRequestId().trim();
        if (clientRequestId.isEmpty() || clientRequestId.length() > 64) {
            throw new BizException(4001, "clientRequestId 不能为空且长度不超过 64 位");
        }
        LocalDateTime now = demoService.effectiveNow(userId);
        ResolvedLocation loc = locationService.resolve(userId, req.toLocationPayload());

        // 幂等：同一用户相同 clientRequestId 直接返回原胶囊摘要
        Capsule existing = findExisting(userId, clientRequestId);
        if (existing != null) {
            return toSummary(existing, evaluator.evaluate(existing, loc, now), countReplies(existing.getId()));
        }

        String title = req.getTitle() == null ? "" : req.getTitle().trim();
        if (title.isEmpty()) {
            throw new BizException(4001, "标题不能为空");
        }
        if (title.length() > 100) {
            throw new BizException(4001, "标题长度不能超过 100 个字符");
        }
        String content = req.getContent();
        if (content == null || content.trim().isEmpty()) {
            throw new BizException(4001, "信件正文不能为空");
        }
        if (content.length() > 15000) {
            throw new BizException(4001, "信件正文不能超过 15000 字");
        }
        String moodTag = req.getMoodTag() == null || req.getMoodTag().trim().isEmpty()
                ? "期许" : req.getMoodTag().trim();
        if (moodTag.length() > 20) {
            throw new BizException(4001, "心情标签长度不能超过 20 个字符");
        }
        int themeStyle = req.getThemeStyle() == null ? 1 : req.getThemeStyle();
        if (themeStyle < 1 || themeStyle > 81) {
            throw new BizException(4001, "信封样式不合法");
        }
        Integer unlockType = req.getUnlockType();
        if (unlockType == null || unlockType < 1 || unlockType > 4) {
            throw new BizException(4001, "解锁类型不合法");
        }

        if (req.getParentCapsuleId() != null) {
            Capsule parent = capsuleMapper.selectById(req.getParentCapsuleId());
            if (parent == null) {
                throw new BizException(4040, "前驱胶囊不存在或已销毁");
            }
            if (!Objects.equals(parent.getUserId(), userId)) {
                throw new BizException(4030, "无权关联该胶囊");
            }
        }
        if (req.getImageFileId() != null) {
            fileService.ensureBindable(userId, req.getImageFileId());
        }

        int radius = 300;
        LocalDateTime unlockTime = null;
        String randomRangeType = null;
        Double targetLat = null;
        Double targetLng = null;
        String locationName = null;
        int hasLeft = 1;

        if (unlockType == 1 || unlockType == 3) {
            unlockTime = TimeUtil.parseDateTime(req.getUnlockTime(), "解锁时间");
            if (!unlockTime.isAfter(now)) {
                throw new BizException(4001, "解锁时间必须晚于当前时间");
            }
        }
        if (unlockType == 2 || unlockType == 3) {
            if (req.getTargetLat() == null || req.getTargetLng() == null) {
                throw new BizException(4001, "请选择目标地点");
            }
            if (req.getTargetLat().isNaN() || req.getTargetLng().isNaN()
                    || Math.abs(req.getTargetLat()) > 90 || Math.abs(req.getTargetLng()) > 180) {
                throw new BizException(4001, "目标地点坐标不合法");
            }
            radius = req.getUnlockRadius() == null ? 300 : req.getUnlockRadius();
            if (radius != 100 && radius != 300 && radius != 500) {
                throw new BizException(4001, "解锁半径仅支持 100 / 300 / 500 米");
            }
            targetLat = req.getTargetLat();
            targetLng = req.getTargetLng();
            locationName = req.getLocationName() == null ? null : req.getLocationName().trim();
            if (locationName != null && locationName.length() > 120) {
                throw new BizException(4001, "地点名称过长");
            }
            if (locationName != null && locationName.isEmpty()) {
                locationName = null;
            }
            // PRD 6.2：地点胶囊 / 时空双重胶囊必须携带有效定位，否则拒绝创建
            // （不再降级为 has_left_since_create = 1，避免绕过“创建时在范围内需离开再进入”的规则）
            if (loc.isAbsent()) {
                throw new BizException(4001, "封存地点胶囊需要有效定位，请开启定位后重试");
            }
            if (loc.isInvalid()) {
                throw new BizException(4001, loc.getError() == null
                        ? "定位无效，请刷新定位后重试" : loc.getError());
            }
            // 创建时已在目标范围内 → has_left_since_create = 0（地点胶囊需离开后再次进入）
            double distance = GeoUtils.distanceMeters(loc.getLat(), loc.getLng(), targetLat, targetLng);
            hasLeft = distance <= radius + 1e-9 ? 0 : 1;
        }
        if (unlockType == 4) {
            String range = req.getRandomRangeType();
            if (range == null || !randomBoxEngine.isSupportedRange(range)) {
                throw new BizException(4001, "随机盲盒范围不合法");
            }
            randomRangeType = range;
            LocalDate birthday = null;
            if (RandomBoxEngine.RANGE_BIRTHDAY.equals(range)) {
                User user = userMapper.selectById(userId);
                birthday = user == null ? null : user.getBirthday();
                if (birthday == null) {
                    throw new BizException(4001, "请先在“我的”中设置生日后再创建生日盲盒");
                }
            }
            unlockTime = randomBoxEngine.computeUnlockTime(now.toLocalDate(), range, birthday);
        }

        Capsule capsule = new Capsule();
        capsule.setUserId(userId);
        capsule.setParentCapsuleId(req.getParentCapsuleId());
        capsule.setClientRequestId(clientRequestId);
        capsule.setTitle(title);
        capsule.setContent(content);
        capsule.setImageFileId(req.getImageFileId());
        capsule.setMoodTag(moodTag);
        capsule.setThemeStyle(themeStyle);
        capsule.setUnlockType(unlockType);
        capsule.setRandomRangeType(randomRangeType);
        capsule.setUnlockTime(unlockTime);
        capsule.setTargetLat(targetLat);
        capsule.setTargetLng(targetLng);
        capsule.setLocationName(locationName);
        if (targetLat != null && req.getLocationAddress() != null) {
            String address = req.getLocationAddress().trim();
            if (address.length() > 512) throw new BizException(4001, "地点地址过长");
            capsule.setLocationAddress(address);
        }
        capsule.setUnlockRadius(radius);
        capsule.setHasLeftSinceCreate(hasLeft);
        capsule.setStatus(0);
        capsule.setNotifiedReady(0);
        capsule.setCreatedAt(now);
        capsule.setUnlockedAt(null);
        try {
            capsuleMapper.insert(capsule);
        } catch (DuplicateKeyException e) {
            Capsule duplicated = findExisting(userId, clientRequestId);
            if (duplicated != null) {
                return toSummary(duplicated, evaluator.evaluate(duplicated, loc, now),
                        countReplies(duplicated.getId()));
            }
            throw new BizException(4090, "请求重复，请刷新后重试");
        }
        if (req.getImageFileId() != null) {
            fileService.bindToCapsule(userId, req.getImageFileId(), capsule.getId());
        }
        return toSummary(capsule, evaluator.evaluate(capsule, loc, now), 0);
    }

    // ------------------------------------------------------------------ 详情

    @Transactional
    public CapsuleDetail detail(long userId, long id, LocationPayload locPayload) {
        Capsule capsule = requireOwned(userId, id);
        LocalDateTime now = demoService.effectiveNow(userId);
        ResolvedLocation loc = locationService.resolve(userId, locPayload);
        markLeftIfNeeded(capsule, loc, userId);
        CapsuleEvaluator.Evaluation ev = evaluator.evaluate(capsule, loc, now);
        return buildDetail(capsule, ev);
    }

    // ------------------------------------------------------------------ 原子拆封

    @Transactional
    public CapsuleDetail unlock(long userId, long id, LocationPayload payload) {
        Capsule capsule = requireOwned(userId, id);
        LocalDateTime now = demoService.effectiveNow(userId);
        ResolvedLocation loc = locationService.resolve(userId, payload);
        markLeftIfNeeded(capsule, loc, userId);
        CapsuleEvaluator.Evaluation ev = evaluator.evaluate(capsule, loc, now);

        // 已开启：幂等返回原详情，保持首次 unlocked_at 不变
        if (capsule.getStatus() != null && capsule.getStatus() == 1) {
            return buildDetail(capsule, ev);
        }

        int type = capsule.getUnlockType() == null ? 1 : capsule.getUnlockType();
        if (type == 1) {
            if (!ev.isTimeReached()) {
                Map<String, Object> data = new LinkedHashMap<>();
                data.put("remainingSeconds", ev.getRemainingSeconds());
                data.put("unlockTime", TimeUtil.format(capsule.getUnlockTime()));
                throw new BizException(4004, "时间条件尚未满足，请耐心等待", data);
            }
        } else if (type == 4) {
            if (!ev.isTimeReached()) {
                // 盲盒未到时机：data 必须为 null，严格防止泄露真实开启时间
                throw new BizException(4003, "时机未到，请静候缘分", null);
            }
        } else if (type == 2) {
            if (loc.isValid()) {
                if (!ev.isLocationReached()) {
                    String message = ev.isWithinRadius() && !ev.isHasLeftSinceCreate()
                            ? "你创建胶囊时就在附近，需离开后再回到这里才能开启"
                            : "尚未进入目标地点范围，请靠近后再试";
                    throw new BizException(4002, message, locationData(ev, true));
                }
            } else if (loc.isAbsent()) {
                throw new BizException(4002, "尚未获得有效定位，无法校验地点条件", locationData(ev, false));
            } else {
                throw new BizException(4001, loc.getError() == null
                        ? "定位无效，请刷新定位后重试" : loc.getError());
            }
        } else if (type == 3) {
            if (loc.isInvalid()) {
                throw new BizException(4001, loc.getError() == null
                        ? "定位无效，请刷新定位后重试" : loc.getError());
            }
            // 未上报定位（ABSENT）不单独报 4001：按 PRD 4005 返回 dualData（locationReached=false），
            // 由客户端弹窗同时展示时间与地点两项条件；定位非法（精度/过期/坐标系）才按 4001 提示原文。
            if (!(ev.isTimeReached() && ev.isLocationReached())) {
                throw new BizException(4005, "时空双重条件尚未全部满足", dualData(ev, loc.isValid()));
            }
        }

        // 原子条件更新：WHERE id = ? AND user_id = ? AND status = 0
        int updated = capsuleMapper.update(null, new LambdaUpdateWrapper<Capsule>()
                .eq(Capsule::getId, id)
                .eq(Capsule::getUserId, userId)
                .eq(Capsule::getStatus, 0)
                .set(Capsule::getStatus, 1)
                .set(Capsule::getUnlockedAt, now));

        Capsule latest = capsuleMapper.selectById(id);
        if (latest == null) {
            throw new BizException(4040, "胶囊不存在或已销毁");
        }
        if (updated == 0 && (latest.getStatus() == null || latest.getStatus() != 1)) {
            throw new BizException(4090, "胶囊状态已变更，请刷新后重试");
        }
        CapsuleEvaluator.Evaluation after = evaluator.evaluate(latest, loc, now);
        return buildDetail(latest, after);
    }

    // ------------------------------------------------------------------ 地点离开感知

    @Transactional
    public Map<String, Object> locationPing(long userId, long id, LocationPayload payload) {
        Capsule capsule = requireOwned(userId, id);
        ResolvedLocation loc = locationService.resolve(userId, payload);
        if (!loc.isValid()) {
            if (loc.isAbsent()) {
                throw new BizException(4001, "缺少有效定位，请开启定位后重试");
            }
            throw new BizException(4001, loc.getError());
        }
        LocalDateTime now = demoService.effectiveNow(userId);
        markLeftIfNeeded(capsule, loc, userId);
        CapsuleEvaluator.Evaluation ev = evaluator.evaluate(capsule, loc, now);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("hasLeftSinceCreate", ev.isHasLeftSinceCreate());
        data.put("canOpen", ev.isCanOpen());
        return data;
    }

    // ------------------------------------------------------------------ 通知巡检与 ACK

    public List<ReadyCapsule> checkReady(long userId, LocationPayload locPayload) {
        LocalDateTime now = demoService.effectiveNow(userId);
        ResolvedLocation loc = locationService.resolve(userId, locPayload);
        List<Capsule> list = capsuleMapper.selectList(new LambdaQueryWrapper<Capsule>()
                .eq(Capsule::getUserId, userId)
                .eq(Capsule::getStatus, 0)
                .eq(Capsule::getNotifiedReady, 0)
                .orderByAsc(Capsule::getCreatedAt));
        List<ReadyCapsule> result = new ArrayList<>();
        for (Capsule c : list) {
            CapsuleEvaluator.Evaluation ev = evaluator.evaluate(c, loc, now);
            if (ev.isCanOpen()) {
                ReadyCapsule item = new ReadyCapsule();
                item.setCapsuleId(c.getId());
                item.setTitle(c.getTitle());
                item.setUnlockType(c.getUnlockType());
                result.add(item);
            }
        }
        return result;
    }

    @Transactional
    public void ackNotification(long userId, long id) {
        Capsule capsule = requireOwned(userId, id);
        if (capsule.getNotifiedReady() != null && capsule.getNotifiedReady() == 1) {
            return;
        }
        capsuleMapper.update(null, new LambdaUpdateWrapper<Capsule>()
                .eq(Capsule::getId, id)
                .eq(Capsule::getUserId, userId)
                .set(Capsule::getNotifiedReady, 1));
    }

    // ------------------------------------------------------------------ 销毁

    @Transactional
    public void delete(long userId, long id) {
        Capsule capsule = capsuleMapper.selectById(id);
        if (capsule == null) {
            // 幂等：目标已不存在直接视为成功
            return;
        }
        if (!Objects.equals(capsule.getUserId(), userId)) {
            throw new BizException(4030, "无权操作该胶囊");
        }
        List<CapsuleReply> replies = replyMapper.selectList(new LambdaQueryWrapper<CapsuleReply>()
                .eq(CapsuleReply::getCapsuleId, id));
        Set<Long> fileIds = new LinkedHashSet<>();
        if (capsule.getImageFileId() != null) {
            fileIds.add(capsule.getImageFileId());
        }
        for (CapsuleReply reply : replies) {
            if (reply.getCompareImageFileId() != null) {
                fileIds.add(reply.getCompareImageFileId());
            }
        }
        // 子胶囊保留，仅解除父子关联
        capsuleMapper.update(null, new LambdaUpdateWrapper<Capsule>()
                .eq(Capsule::getParentCapsuleId, id)
                .set(Capsule::getParentCapsuleId, null));
        replyMapper.delete(new LambdaQueryWrapper<CapsuleReply>().eq(CapsuleReply::getCapsuleId, id));
        capsuleMapper.delete(new LambdaQueryWrapper<Capsule>()
                .eq(Capsule::getId, id)
                .eq(Capsule::getUserId, userId));
        fileService.deleteFilesByIds(fileIds);
    }

    // ------------------------------------------------------------------ 内部辅助

    /**
     * 地点/双重胶囊：未开启、创建时在目标范围内（has_left_since_create = 0）且本次定位有效且在半径外时，
     * 将 has_left_since_create 原子置 1。作为 location-ping 的兜底，list / detail / unlock 均会调用，
     * 保证即使用户端未主动 ping，离开范围这一事实也能落库。
     */
    private void markLeftIfNeeded(Capsule capsule, ResolvedLocation loc, long userId) {
        if (capsule == null || loc == null || !loc.isValid()) {
            return;
        }
        if (capsule.getStatus() != null && capsule.getStatus() != 0) {
            return;
        }
        int type = capsule.getUnlockType() == null ? 1 : capsule.getUnlockType();
        if (type != 2 && type != 3) {
            return;
        }
        if (capsule.getHasLeftSinceCreate() == null || capsule.getHasLeftSinceCreate() != 0) {
            return;
        }
        if (capsule.getTargetLat() == null || capsule.getTargetLng() == null) {
            return;
        }
        double distance = GeoUtils.distanceMeters(loc.getLat(), loc.getLng(),
                capsule.getTargetLat(), capsule.getTargetLng());
        int radius = capsule.getUnlockRadius() == null ? 300 : capsule.getUnlockRadius();
        if (distance <= radius + 1e-9) {
            return;
        }
        int updated = capsuleMapper.update(null, new LambdaUpdateWrapper<Capsule>()
                .eq(Capsule::getId, capsule.getId())
                .eq(Capsule::getUserId, userId)
                .eq(Capsule::getStatus, 0)
                .eq(Capsule::getHasLeftSinceCreate, 0)
                .set(Capsule::getHasLeftSinceCreate, 1));
        if (updated > 0) {
            // 同步内存态，保证本次请求的返回值（hasLeftSinceCreate / canOpen）与库中一致
            capsule.setHasLeftSinceCreate(1);
        }
    }

    private Capsule findExisting(long userId, String clientRequestId) {
        return capsuleMapper.selectOne(new LambdaQueryWrapper<Capsule>()
                .eq(Capsule::getUserId, userId)
                .eq(Capsule::getClientRequestId, clientRequestId));
    }

    private Capsule requireOwned(long userId, long id) {
        Capsule capsule = capsuleMapper.selectById(id);
        if (capsule == null) {
            throw new BizException(4040, "胶囊不存在或已销毁");
        }
        if (!Objects.equals(capsule.getUserId(), userId)) {
            throw new BizException(4030, "无权访问该胶囊");
        }
        return capsule;
    }

    private int countReplies(Long capsuleId) {
        Long count = replyMapper.selectCount(new LambdaQueryWrapper<CapsuleReply>()
                .eq(CapsuleReply::getCapsuleId, capsuleId));
        return count == null ? 0 : count.intValue();
    }

    private boolean unlockTimeVisible(Capsule c, boolean opened) {
        if (opened) {
            return true;
        }
        return c.getUnlockType() == null || c.getUnlockType() != 4;
    }

    private CapsuleSummary toSummary(Capsule c, CapsuleEvaluator.Evaluation ev, int replyCount) {
        boolean opened = c.getStatus() != null && c.getStatus() == 1;
        CapsuleSummary s = new CapsuleSummary();
        s.setId(c.getId());
        s.setTitle(c.getTitle());
        s.setMoodTag(c.getMoodTag());
        s.setThemeStyle(c.getThemeStyle());
        s.setUnlockType(c.getUnlockType());
        s.setRandomRangeType(c.getUnlockType() != null && c.getUnlockType() == 4 ? c.getRandomRangeType() : null);
        s.setUnlockTime(unlockTimeVisible(c, opened) ? TimeUtil.format(c.getUnlockTime()) : null);
        s.setLocationName(c.getLocationName());
        s.setUnlockRadius(c.getUnlockRadius());
        s.setCurrentDistance(ev.getCurrentDistance());
        s.setStatus(c.getStatus());
        s.setCanOpen(ev.isCanOpen());
        s.setNotifiedReady(c.getNotifiedReady());
        s.setReplyCount(replyCount);
        s.setContent(opened ? c.getContent() : null);
        s.setImageFileId(opened ? c.getImageFileId() : null);
        s.setCreatedAt(TimeUtil.format(c.getCreatedAt()));
        s.setHasLeftSinceCreate(ev.isHasLeftSinceCreate());
        return s;
    }

    private CapsuleDetail buildDetail(Capsule c, CapsuleEvaluator.Evaluation ev) {
        boolean opened = c.getStatus() != null && c.getStatus() == 1;
        CapsuleDetail d = new CapsuleDetail();
        d.setId(c.getId());
        d.setParentCapsuleId(c.getParentCapsuleId());
        d.setTitle(c.getTitle());
        d.setMoodTag(c.getMoodTag());
        d.setThemeStyle(c.getThemeStyle());
        d.setUnlockType(c.getUnlockType());
        d.setRandomRangeType(c.getUnlockType() != null && c.getUnlockType() == 4 ? c.getRandomRangeType() : null);
        d.setUnlockTime(unlockTimeVisible(c, opened) ? TimeUtil.format(c.getUnlockTime()) : null);
        d.setTargetLat(opened ? c.getTargetLat() : null);
        d.setTargetLng(opened ? c.getTargetLng() : null);
        d.setLocationName(c.getLocationName());
        d.setLocationAddress(c.getLocationAddress());
        d.setUnlockRadius(c.getUnlockRadius());
        d.setCurrentDistance(ev.getCurrentDistance());
        d.setHasLeftSinceCreate(ev.isHasLeftSinceCreate());
        d.setStatus(c.getStatus());
        d.setCanOpen(ev.isCanOpen());
        d.setNotifiedReady(c.getNotifiedReady());
        d.setCreatedAt(TimeUtil.format(c.getCreatedAt()));
        d.setUnlockedAt(TimeUtil.format(c.getUnlockedAt()));
        d.setContent(opened ? c.getContent() : null);
        d.setImageFileId(opened ? c.getImageFileId() : null);

        List<ReplyItem> replies = new ArrayList<>();
        int replyCount = 0;
        if (opened) {
            List<CapsuleReply> rows = replyMapper.selectList(new LambdaQueryWrapper<CapsuleReply>()
                    .eq(CapsuleReply::getCapsuleId, c.getId())
                    .orderByAsc(CapsuleReply::getCreatedAt)
                    .orderByAsc(CapsuleReply::getId));
            for (CapsuleReply row : rows) {
                replies.add(toReplyItem(row));
            }
            replyCount = rows.size();
        }
        d.setReplies(replies);
        d.setReplyCount(replyCount);
        return d;
    }

    private ReplyItem toReplyItem(CapsuleReply row) {
        ReplyItem item = new ReplyItem();
        item.setId(row.getId());
        item.setReplyContent(row.getReplyContent());
        item.setCreatedAt(TimeUtil.format(row.getCreatedAt()));
        item.setCompareImageFileId(row.getCompareImageFileId());
        return item;
    }

    private Map<String, Object> locationData(CapsuleEvaluator.Evaluation ev, boolean locationAvailable) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("currentDistance", locationAvailable ? ev.getCurrentDistance() : null);
        data.put("unlockRadius", ev.getUnlockRadius());
        data.put("remainingDistance", locationAvailable ? ev.getRemainingDistance() : null);
        data.put("hasLeftSinceCreate", ev.isHasLeftSinceCreate());
        return data;
    }

    private Map<String, Object> dualData(CapsuleEvaluator.Evaluation ev, boolean locationAvailable) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("timeReached", ev.isTimeReached());
        data.put("remainingSeconds", ev.isTimeReached() ? 0L : ev.getRemainingSeconds());
        data.put("locationReached", ev.isLocationReached());
        data.put("currentDistance", locationAvailable ? ev.getCurrentDistance() : null);
        data.put("unlockRadius", ev.getUnlockRadius());
        data.put("remainingDistance", locationAvailable ? ev.getRemainingDistance() : null);
        return data;
    }
}
