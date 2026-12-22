package com.timespace.mailbox.server.config;

import com.timespace.mailbox.server.common.BizException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 鉴权拦截器单测：缺少/非法 Token 统一返回 4010，合法 Token 写入 userId 属性。
 */
class AuthInterceptorTest {

    private final TokenService tokenService = mock(TokenService.class);
    private final AuthInterceptor interceptor = new AuthInterceptor(tokenService);

    @Test
    void missingAuthorizationHeaderReturns4010() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/capsules");

        BizException ex = assertThrows(BizException.class,
                () -> interceptor.preHandle(request, new MockHttpServletResponse(), new Object()));

        assertEquals(4010, ex.getCode());
    }

    @Test
    void invalidTokenReturns4010() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/capsules");
        request.addHeader("Authorization", "Bearer bad-token");
        when(tokenService.verify("bad-token")).thenReturn(null);

        BizException ex = assertThrows(BizException.class,
                () -> interceptor.preHandle(request, new MockHttpServletResponse(), new Object()));

        assertEquals(4010, ex.getCode());
    }

    @Test
    void validTokenInjectsUserIdAndPasses() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/capsules");
        request.addHeader("Authorization", "Bearer good-token");
        when(tokenService.verify("good-token")).thenReturn(7L);

        boolean pass = interceptor.preHandle(request, new MockHttpServletResponse(), new Object());

        assertTrue(pass);
        assertEquals(7L, request.getAttribute(AuthInterceptor.ATTR_USER_ID));
    }

    @Test
    void optionsRequestIsAllowedWithoutToken() {
        MockHttpServletRequest request = new MockHttpServletRequest("OPTIONS", "/api/capsules");

        boolean pass = interceptor.preHandle(request, new MockHttpServletResponse(), new Object());

        assertTrue(pass);
    }
}
