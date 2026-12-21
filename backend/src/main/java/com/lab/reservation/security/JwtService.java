package com.lab.reservation.security;

import com.lab.reservation.config.AppProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.Date;

/**
 * JWT 签发与校验。
 *
 * 启动时从配置读取签名密钥。检测到占位值时使用进程级随机密钥。
 */
@Slf4j
@Service
public class JwtService {

    /** 常见占位密钥的特征片段，命中任一即视为不可用。 */
    private static final String[] PLACEHOLDER_MARKERS = {"please-change", "change-me"};

    private final SecretKey key;
    private final int expireMinutes;

    public JwtService(AppProperties properties) {
        this.key = Keys.hmacShaKeyFor(
                resolveSecret(properties.getJwt().getSecret()).getBytes(StandardCharsets.UTF_8));
        this.expireMinutes = properties.getJwt().getExpireMinutes();
    }

    /**
     * 解析实际用于签名的密钥。
     *
     * @param configured 配置文件中声明的密钥，可能为占位值
     * @return 可安全用于 HMAC 签名的密钥字符串
     */
    private static String resolveSecret(String configured) {
        boolean placeholder = configured == null || configured.isBlank();
        if (!placeholder) {
            for (String marker : PLACEHOLDER_MARKERS) {
                if (configured.contains(marker)) {
                    placeholder = true;
                    break;
                }
            }
        }
        if (!placeholder) {
            return configured;
        }
        byte[] random = new byte[64];
        new SecureRandom().nextBytes(random);
        log.warn("检测到公开的占位 JWT 密钥，已生成本次进程的临时随机密钥（重启后旧令牌失效）。"
                + "生产环境请通过环境变量 JWT_SECRET 配置至少 32 字符的随机串。");
        return Base64.getEncoder().encodeToString(random);
    }

    public String createToken(Long userId, String role, int tokenVersion) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(String.valueOf(userId))
                .claim("role", role)
                .claim("ver", tokenVersion)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(expireMinutes, ChronoUnit.MINUTES)))
                .signWith(key)
                .compact();
    }

    public Claims parseToken(String token) {
        return Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }
}
