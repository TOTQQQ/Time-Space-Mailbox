package com.timespace.mailbox.server.config;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;

/**
 * 无状态 Token 签发与校验：payload(userId.expireEpoch) + HMAC-SHA256 签名。
 * 不依赖数据库会话，服务重启后已签发 Token 仍然有效。
 */
@Slf4j
@Component
public class TokenService {

    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final String DEFAULT_SECRET = "time-space-mailbox-course-secret-2026-change-me";

    @Value("${app.token.secret}")
    private String secret;

    @Value("${app.token.ttl-seconds:2592000}")
    private long ttlSeconds;

    @PostConstruct
    public void warnIfDefaultSecret() {
        if (DEFAULT_SECRET.equals(secret)) {
            log.warn("当前使用可预测的默认 Token 密钥，仅可用于本机课程联调；"
                    + "答辩/局域网演示请设置环境变量 TOKEN_SECRET 覆盖，否则他人可伪造 Token");
        }
    }

    public String issue(long userId) {
        long expire = Instant.now().getEpochSecond() + ttlSeconds;
        String payload = userId + "." + expire;
        String encodedPayload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(payload.getBytes(StandardCharsets.UTF_8));
        String signature = sign(payload);
        return encodedPayload + "." + signature;
    }

    /** 校验通过返回 userId，否则返回 null。 */
    public Long verify(String token) {
        if (token == null || token.isEmpty()) {
            return null;
        }
        String[] parts = token.split("\\.");
        if (parts.length != 2) {
            return null;
        }
        try {
            String payload = new String(Base64.getUrlDecoder().decode(parts[0]), StandardCharsets.UTF_8);
            String expected = sign(payload);
            if (!MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                    parts[1].getBytes(StandardCharsets.UTF_8))) {
                return null;
            }
            String[] fields = payload.split("\\.");
            if (fields.length != 2) {
                return null;
            }
            long userId = Long.parseLong(fields[0]);
            long expire = Long.parseLong(fields[1]);
            if (expire < Instant.now().getEpochSecond()) {
                return null;
            }
            return userId;
        } catch (RuntimeException e) {
            return null;
        }
    }

    private String sign(String payload) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_ALGORITHM));
            byte[] raw = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        } catch (Exception e) {
            throw new IllegalStateException("Token 签名失败", e);
        }
    }
}
