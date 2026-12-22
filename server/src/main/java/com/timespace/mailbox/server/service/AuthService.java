package com.timespace.mailbox.server.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.timespace.mailbox.server.common.BizException;
import com.timespace.mailbox.server.common.TimeUtil;
import com.timespace.mailbox.server.dto.BirthdayRequest;
import com.timespace.mailbox.server.dto.AuthResponse;
import com.timespace.mailbox.server.dto.LoginRequest;
import com.timespace.mailbox.server.dto.RegisterRequest;
import com.timespace.mailbox.server.config.TokenService;
import com.timespace.mailbox.server.entity.User;
import com.timespace.mailbox.server.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 账号服务：注册、登录、生日设置。密码使用 BCrypt 加盐哈希存储。
 */
@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;

    @Transactional
    public AuthResponse register(RegisterRequest req) {
        String username = req == null || req.getUsername() == null ? "" : req.getUsername().trim();
        String password = req == null || req.getPassword() == null ? "" : req.getPassword();
        if (username.length() < 3 || username.length() > 20) {
            throw new BizException(4001, "用户名长度需为 3~20 个字符");
        }
        if (password.length() < 6 || password.length() > 20) {
            throw new BizException(4001, "密码长度需为 6~20 个字符");
        }
        Long exists = userMapper.selectCount(new LambdaQueryWrapper<User>().eq(User::getUsername, username));
        if (exists != null && exists > 0) {
            throw new BizException(4090, "用户名已被注册");
        }
        User user = new User();
        user.setUsername(username);
        user.setPasswordHash(passwordEncoder.encode(password));
        user.setBirthday(null);
        user.setIsDemoAccount(0);
        user.setCreatedAt(TimeUtil.now());
        try {
            userMapper.insert(user);
        } catch (DuplicateKeyException e) {
            throw new BizException(4090, "用户名已被注册");
        }
        return toResponse(user);
    }

    public AuthResponse login(LoginRequest req) {
        String username = req == null || req.getUsername() == null ? "" : req.getUsername().trim();
        String password = req == null || req.getPassword() == null ? "" : req.getPassword();
        if (username.isEmpty() || password.isEmpty()) {
            throw new BizException(4001, "用户名和密码不能为空");
        }
        User user = userMapper.selectOne(new LambdaQueryWrapper<User>().eq(User::getUsername, username));
        if (user == null || !passwordEncoder.matches(password, user.getPasswordHash())) {
            throw new BizException(4001, "用户名或密码错误");
        }
        return toResponse(user);
    }

    @Transactional
    public Map<String, Object> updateBirthday(long userId, BirthdayRequest req) {
        if (req == null) {
            throw new BizException(4001, "请求体不能为空");
        }
        LocalDate birthday = TimeUtil.parseDate(req.getBirthday(), "生日");
        if (birthday.isAfter(LocalDate.now(TimeUtil.ZONE))) {
            throw new BizException(4001, "生日不能晚于今天");
        }
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new BizException(4010, "未登录或登录状态已失效，请重新登录");
        }
        userMapper.update(null, new LambdaUpdateWrapper<User>()
                .eq(User::getId, userId)
                .set(User::getBirthday, birthday));
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("birthday", TimeUtil.formatDate(birthday));
        return data;
    }

    private AuthResponse toResponse(User user) {
        AuthResponse response = new AuthResponse();
        response.setUserId(user.getId());
        response.setUsername(user.getUsername());
        response.setToken(tokenService.issue(user.getId()));
        response.setIsDemoAccount(user.getIsDemoAccount() != null && user.getIsDemoAccount() == 1);
        response.setBirthday(TimeUtil.formatDate(user.getBirthday()));
        return response;
    }
}
