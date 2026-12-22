package com.timespace.mailbox.server.config;

import com.timespace.mailbox.server.common.BizException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 统一 Token 鉴权拦截器：除登录/注册外，所有 /api/** 请求必须携带 Authorization: Bearer <token>。
 */
@Component
@RequiredArgsConstructor
public class AuthInterceptor implements HandlerInterceptor {

    public static final String ATTR_USER_ID = "authUserId";

    private final TokenService tokenService;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        String header = request.getHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            throw new BizException(4010, "未登录或登录状态已失效，请重新登录");
        }
        String token = header.substring("Bearer ".length()).trim();
        Long userId = tokenService.verify(token);
        if (userId == null) {
            throw new BizException(4010, "未登录或登录状态已失效，请重新登录");
        }
        request.setAttribute(ATTR_USER_ID, userId);
        return true;
    }
}
