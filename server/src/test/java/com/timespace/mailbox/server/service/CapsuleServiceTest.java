package com.timespace.mailbox.server.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.timespace.mailbox.server.common.BizException;
import com.timespace.mailbox.server.dto.CapsuleDetail;
import com.timespace.mailbox.server.dto.CapsuleSummary;
import com.timespace.mailbox.server.dto.CreateCapsuleRequest;
import com.timespace.mailbox.server.dto.LocationPayload;
import com.timespace.mailbox.server.entity.Capsule;
import com.timespace.mailbox.server.mapper.CapsuleMapper;
import com.timespace.mailbox.server.mapper.CapsuleReplyMapper;
import com.timespace.mailbox.server.mapper.UserMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 胶囊核心规则单测：地点胶囊定位强校验（AC-006 相关）与“离开创建范围”兜底落库。
 */
@ExtendWith(MockitoExtension.class)
class CapsuleServiceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 22, 12, 0);
    private static final long USER_ID = 1L;
    private static final long CAPSULE_ID = 5L;
    private static final double LIB_LAT = 30.2500;
    private static final double LIB_LNG = 120.1600;

    @Mock
    private CapsuleMapper capsuleMapper;
    @Mock
    private CapsuleReplyMapper replyMapper;
    @Mock
    private UserMapper userMapper;
    @Mock
    private DemoService demoService;
    @Mock
    private LocationService locationService;
    @Mock
    private FileService fileService;

    private CapsuleService capsuleService;

    /** 纯单测无 Spring/MyBatis 上下文，需手动初始化实体元数据，LambdaUpdateWrapper 才能解析列名 */
    @BeforeAll
    static void initTableInfo() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, Capsule.class);
        TableInfoHelper.initTableInfo(assistant, com.timespace.mailbox.server.entity.CapsuleReply.class);
    }

    @BeforeEach
    void setUp() {
        capsuleService = new CapsuleService(capsuleMapper, replyMapper, userMapper, demoService,
                locationService, new CapsuleEvaluator(), new RandomBoxEngine(), fileService);
        lenient().when(demoService.effectiveNow(anyLong())).thenReturn(NOW);
    }

    private ResolvedLocation absent() {
        ResolvedLocation r = new ResolvedLocation();
        r.setState(ResolvedLocation.State.ABSENT);
        return r;
    }

    private ResolvedLocation invalid(String message) {
        ResolvedLocation r = new ResolvedLocation();
        r.setState(ResolvedLocation.State.INVALID);
        r.setError(message);
        return r;
    }

    private ResolvedLocation valid(double lat, double lng) {
        ResolvedLocation r = new ResolvedLocation();
        r.setState(ResolvedLocation.State.VALID);
        r.setLat(lat);
        r.setLng(lng);
        return r;
    }

    private CreateCapsuleRequest locationCreateRequest(int unlockType) {
        CreateCapsuleRequest req = new CreateCapsuleRequest();
        req.setClientRequestId("req-1");
        req.setTitle("图书馆的约定");
        req.setContent("等你回到图书馆再读这封信。");
        req.setUnlockType(unlockType);
        req.setTargetLat(LIB_LAT);
        req.setTargetLng(LIB_LNG);
        req.setUnlockRadius(300);
        if (unlockType == 3) {
            req.setUnlockTime("2027-01-01 09:00:00");
        }
        return req;
    }

    private Capsule sealedLocationCapsule(int unlockType, int hasLeft) {
        Capsule c = new Capsule();
        c.setId(CAPSULE_ID);
        c.setUserId(USER_ID);
        c.setTitle("图书馆的约定");
        c.setContent("内容");
        c.setUnlockType(unlockType);
        c.setStatus(0);
        c.setNotifiedReady(0);
        c.setTargetLat(LIB_LAT);
        c.setTargetLng(LIB_LNG);
        c.setUnlockRadius(300);
        c.setHasLeftSinceCreate(hasLeft);
        c.setCreatedAt(NOW.minusDays(1));
        if (unlockType == 3) {
            c.setUnlockTime(NOW.minusHours(1));
        }
        return c;
    }

    // ---------------------------------------------------------------- 创建校验

    @Test
    void createLocationCapsuleRejectsAbsentLocation() {
        when(locationService.resolve(eq(USER_ID), any(LocationPayload.class))).thenReturn(absent());

        BizException ex = assertThrows(BizException.class,
                () -> capsuleService.create(USER_ID, locationCreateRequest(2)));

        assertEquals(4001, ex.getCode());
        assertTrue(ex.getMessage().contains("有效定位"));
        verify(capsuleMapper, never()).insert(any(Capsule.class));
    }

    @Test
    void createLocationCapsuleRejectsInvalidLocationWithOriginalMessage() {
        when(locationService.resolve(eq(USER_ID), any(LocationPayload.class)))
                .thenReturn(invalid("当前 GPS 信号较弱，请移步空旷处重试"));

        BizException ex = assertThrows(BizException.class,
                () -> capsuleService.create(USER_ID, locationCreateRequest(2)));

        assertEquals(4001, ex.getCode());
        assertEquals("当前 GPS 信号较弱，请移步空旷处重试", ex.getMessage());
        verify(capsuleMapper, never()).insert(any(Capsule.class));
    }

    @Test
    void createDualCapsuleRejectsAbsentLocation() {
        when(locationService.resolve(eq(USER_ID), any(LocationPayload.class))).thenReturn(absent());

        BizException ex = assertThrows(BizException.class,
                () -> capsuleService.create(USER_ID, locationCreateRequest(3)));

        assertEquals(4001, ex.getCode());
        verify(capsuleMapper, never()).insert(any(Capsule.class));
    }

    @Test
    void createLocationCapsuleWithinRangeStoresHasLeftZero() {
        when(locationService.resolve(eq(USER_ID), any(LocationPayload.class)))
                .thenReturn(valid(LIB_LAT, LIB_LNG));

        CapsuleSummary summary = capsuleService.create(USER_ID, locationCreateRequest(2));

        ArgumentCaptor<Capsule> captor = ArgumentCaptor.forClass(Capsule.class);
        verify(capsuleMapper).insert(captor.capture());
        assertEquals(0, captor.getValue().getHasLeftSinceCreate());
        assertFalse(summary.getHasLeftSinceCreate());
        assertFalse(summary.getCanOpen());
    }

    @Test
    void createLocationCapsuleOutsideRangeStoresHasLeftOne() {
        // 经度差 0.02 度≈1.9km，远超 300 米半径
        when(locationService.resolve(eq(USER_ID), any(LocationPayload.class)))
                .thenReturn(valid(LIB_LAT, LIB_LNG + 0.02));

        capsuleService.create(USER_ID, locationCreateRequest(2));

        ArgumentCaptor<Capsule> captor = ArgumentCaptor.forClass(Capsule.class);
        verify(capsuleMapper).insert(captor.capture());
        assertEquals(1, captor.getValue().getHasLeftSinceCreate());
    }

    @Test
    void createRejectsContentLongerThan15000Chars() {
        CreateCapsuleRequest req = locationCreateRequest(1);
        req.setContent("字".repeat(15001));
        when(locationService.resolve(eq(USER_ID), any(LocationPayload.class)))
                .thenReturn(valid(LIB_LAT, LIB_LNG));

        BizException ex = assertThrows(BizException.class, () -> capsuleService.create(USER_ID, req));

        assertEquals(4001, ex.getCode());
        verify(capsuleMapper, never()).insert(any(Capsule.class));
    }

    // ---------------------------------------------------------------- 离开范围兜底落库

    @Test
    void detailMarksLeftWhenOutsideRadius() {
        Capsule c = sealedLocationCapsule(2, 0);
        when(capsuleMapper.selectById(CAPSULE_ID)).thenReturn(c);
        when(locationService.resolve(eq(USER_ID), any(LocationPayload.class)))
                .thenReturn(valid(LIB_LAT, LIB_LNG + 0.02));
        when(capsuleMapper.update(any(), any())).thenReturn(1);

        CapsuleDetail detail = capsuleService.detail(USER_ID, CAPSULE_ID, new LocationPayload());

        assertTrue(detail.getHasLeftSinceCreate());
        verify(capsuleMapper, times(1)).update(any(), any());
        assertEquals(1, c.getHasLeftSinceCreate());
    }

    @Test
    void detailDoesNotMarkLeftWhenInsideRadius() {
        Capsule c = sealedLocationCapsule(2, 0);
        when(capsuleMapper.selectById(CAPSULE_ID)).thenReturn(c);
        when(locationService.resolve(eq(USER_ID), any(LocationPayload.class)))
                .thenReturn(valid(LIB_LAT, LIB_LNG));

        CapsuleDetail detail = capsuleService.detail(USER_ID, CAPSULE_ID, new LocationPayload());

        assertFalse(detail.getHasLeftSinceCreate());
        verify(capsuleMapper, never()).update(any(), any());
    }

    @Test
    void listMarksLeftAndReflectsReadyAfterReturning() {
        Capsule c = sealedLocationCapsule(2, 0);
        when(capsuleMapper.selectList(any())).thenReturn(java.util.List.of(c));
        when(locationService.resolve(eq(USER_ID), any(LocationPayload.class)))
                .thenReturn(valid(LIB_LAT, LIB_LNG + 0.02));
        when(capsuleMapper.update(any(), any())).thenReturn(1);

        var page = capsuleService.list(USER_ID, "ALL", new LocationPayload(), 1, 20);

        verify(capsuleMapper, times(1)).update(any(), any());
        assertEquals(1, page.getRecords().size());
        assertTrue(page.getRecords().get(0).getHasLeftSinceCreate());
        assertEquals(0L, page.getReadyCount());
    }

    // ---------------------------------------------------------------- 拆封判定（AC-006）

    @Test
    void unlockFailsWith4002WhenNeverLeftAfterCreatingInRange() {
        Capsule c = sealedLocationCapsule(2, 0);
        when(capsuleMapper.selectById(CAPSULE_ID)).thenReturn(c);
        when(locationService.resolve(eq(USER_ID), any(LocationPayload.class)))
                .thenReturn(valid(LIB_LAT, LIB_LNG));

        BizException ex = assertThrows(BizException.class,
                () -> capsuleService.unlock(USER_ID, CAPSULE_ID, new LocationPayload()));

        assertEquals(4002, ex.getCode());
        assertTrue(ex.getMessage().contains("离开"));
        verify(capsuleMapper, never()).update(any(), any());
    }

    @Test
    void unlockFailsWith4002WhenOutsideRangeAndMarksLeft() {
        Capsule c = sealedLocationCapsule(2, 0);
        when(capsuleMapper.selectById(CAPSULE_ID)).thenReturn(c);
        when(locationService.resolve(eq(USER_ID), any(LocationPayload.class)))
                .thenReturn(valid(LIB_LAT, LIB_LNG + 0.02));
        when(capsuleMapper.update(any(), any())).thenReturn(1);

        BizException ex = assertThrows(BizException.class,
                () -> capsuleService.unlock(USER_ID, CAPSULE_ID, new LocationPayload()));

        assertEquals(4002, ex.getCode());
        assertTrue(ex.getMessage().contains("尚未进入目标地点范围"));
        assertEquals(1, c.getHasLeftSinceCreate());
    }

    @Test
    void unlockSucceedsAfterLeavingAndReturning() {
        Capsule c = sealedLocationCapsule(2, 1);
        when(capsuleMapper.selectById(CAPSULE_ID)).thenReturn(c);
        when(locationService.resolve(eq(USER_ID), any(LocationPayload.class)))
                .thenReturn(valid(LIB_LAT, LIB_LNG));
        when(capsuleMapper.update(any(), any())).thenAnswer(inv -> {
            c.setStatus(1);
            c.setUnlockedAt(NOW);
            return 1;
        });

        CapsuleDetail detail = capsuleService.unlock(USER_ID, CAPSULE_ID, new LocationPayload());

        assertEquals(1, detail.getStatus());
        assertNotNull(detail.getUnlockedAt());
        assertTrue(detail.getCanOpen());
    }

    @Test
    void unlockDualCapsuleFailsWith4005UntilBothConditionsMet() {
        Capsule c = sealedLocationCapsule(3, 1);
        c.setUnlockTime(NOW.plusHours(2));
        when(capsuleMapper.selectById(CAPSULE_ID)).thenReturn(c);
        when(locationService.resolve(eq(USER_ID), any(LocationPayload.class)))
                .thenReturn(valid(LIB_LAT, LIB_LNG));

        BizException ex = assertThrows(BizException.class,
                () -> capsuleService.unlock(USER_ID, CAPSULE_ID, new LocationPayload()));

        assertEquals(4005, ex.getCode());
        verify(capsuleMapper, never()).update(any(), any());
    }

    @Test
    void unlockDualCapsuleWithoutLocationReturns4005WithDualData() {
        Capsule c = sealedLocationCapsule(3, 1);
        when(capsuleMapper.selectById(CAPSULE_ID)).thenReturn(c);
        when(locationService.resolve(eq(USER_ID), any(LocationPayload.class))).thenReturn(absent());

        BizException ex = assertThrows(BizException.class,
                () -> capsuleService.unlock(USER_ID, CAPSULE_ID, new LocationPayload()));

        assertEquals(4005, ex.getCode());
        assertNotNull(ex.getData());
        verify(capsuleMapper, never()).update(any(), any());
    }

    @Test
    void unlockType1BeforeTimeReturns4004WithUnlockTime() {
        Capsule c = sealedLocationCapsule(1, 1);
        c.setUnlockTime(NOW.plusHours(2));
        when(capsuleMapper.selectById(CAPSULE_ID)).thenReturn(c);
        when(locationService.resolve(eq(USER_ID), any(LocationPayload.class)))
                .thenReturn(absent());

        BizException ex = assertThrows(BizException.class,
                () -> capsuleService.unlock(USER_ID, CAPSULE_ID, new LocationPayload()));

        assertEquals(4004, ex.getCode());
        assertNotNull(ex.getData());
    }
}
