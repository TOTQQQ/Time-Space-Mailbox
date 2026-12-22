package com.timespace.mailbox.server.service;

import com.timespace.mailbox.server.common.BizException;
import com.timespace.mailbox.server.dto.DemoAdvanceTimeRequest;
import com.timespace.mailbox.server.entity.User;
import com.timespace.mailbox.server.mapper.CapsuleMapper;
import com.timespace.mailbox.server.mapper.CapsuleReplyMapper;
import com.timespace.mailbox.server.mapper.DemoSessionMapper;
import com.timespace.mailbox.server.mapper.UserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

/**
 * 演示沙盒隔离单测（AC-018）：普通账号调用任何 /api/demo/** 对应服务方法必须返回 4030。
 */
@ExtendWith(MockitoExtension.class)
class DemoServiceTest {

    @Mock
    private UserMapper userMapper;
    @Mock
    private DemoSessionMapper demoSessionMapper;
    @Mock
    private CapsuleMapper capsuleMapper;
    @Mock
    private CapsuleReplyMapper capsuleReplyMapper;
    @Mock
    private FileService fileService;
    @Mock
    private PasswordEncoder passwordEncoder;

    private DemoService demoService;

    @BeforeEach
    void setUp() {
        demoService = new DemoService(userMapper, demoSessionMapper, capsuleMapper,
                capsuleReplyMapper, fileService, new RandomBoxEngine(), passwordEncoder);
    }

    private void normalUser(long userId) {
        User user = new User();
        user.setId(userId);
        user.setUsername("alice");
        user.setIsDemoAccount(0);
        when(userMapper.selectById(userId)).thenReturn(user);
    }

    @Test
    void normalAccountCannotReadDemoState() {
        normalUser(2L);
        BizException ex = assertThrows(BizException.class, () -> demoService.state(2L));
        assertEquals(4030, ex.getCode());
    }

    @Test
    void normalAccountCannotAdvanceTime() {
        normalUser(2L);
        DemoAdvanceTimeRequest req = new DemoAdvanceTimeRequest();
        req.setAddSeconds(60L);
        BizException ex = assertThrows(BizException.class, () -> demoService.advanceTime(2L, req));
        assertEquals(4030, ex.getCode());
    }

    @Test
    void normalAccountCannotSetLocation() {
        normalUser(2L);
        BizException ex = assertThrows(BizException.class,
                () -> demoService.setLocation(2L, new com.timespace.mailbox.server.dto.DemoSetLocationRequest()));
        assertEquals(4030, ex.getCode());
    }

    @Test
    void normalAccountCannotTriggerBlindbox() {
        normalUser(2L);
        BizException ex = assertThrows(BizException.class, () -> demoService.triggerBlindbox(2L, null));
        assertEquals(4030, ex.getCode());
    }

    @Test
    void normalAccountCannotResetDemoData() {
        normalUser(2L);
        BizException ex = assertThrows(BizException.class, () -> demoService.reset(2L));
        assertEquals(4030, ex.getCode());
    }
}
