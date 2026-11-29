package com.pclabel.auth;

import com.pclabel.user.SysUser;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;

@Service
public class JwtService {
    private final SecretKey key;
    private final long accessTtlMinutes;
    private final long refreshTtlDays;

    public JwtService(@Value("${pclabel.jwt.secret}") String secret,
                      @Value("${pclabel.jwt.access-ttl-minutes}") long accessTtlMinutes,
                      @Value("${pclabel.jwt.refresh-ttl-days}") long refreshTtlDays) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(secret.getBytes(StandardCharsets.UTF_8));
            this.key = new SecretKeySpec(digest, "HmacSHA256");
        } catch (Exception e) {
            throw new IllegalStateException("Failed to init JWT key", e);
        }
        this.accessTtlMinutes = accessTtlMinutes;
        this.refreshTtlDays = refreshTtlDays;
    }

    public String createAccessToken(SysUser user) {
        return create(user, "access", Duration.ofMinutes(accessTtlMinutes));
    }

    public String createRefreshToken(SysUser user) {
        return create(user, "refresh", Duration.ofDays(refreshTtlDays));
    }

    public long refreshTtlSeconds() {
        return Duration.ofDays(refreshTtlDays).toSeconds();
    }

    private String create(SysUser user, String type, Duration ttl) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(String.valueOf(user.getId()))
                .claim("username", user.getUsername())
                .claim("role", user.getSystemRole())
                .claim("typ", type)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(ttl)))
                .signWith(key)
                .compact();
    }

    public Claims parse(String token) {
        return Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
    }
}
