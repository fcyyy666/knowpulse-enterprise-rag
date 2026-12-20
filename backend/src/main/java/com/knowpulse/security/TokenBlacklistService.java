package com.knowpulse.security;

import com.knowpulse.config.JwtProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.time.Instant;
import java.util.Date;

@Service
@RequiredArgsConstructor
public class TokenBlacklistService {

    private static final String BLACKLIST_PREFIX = "kp:auth:blacklist:";
    private static final String REVOKE_BEFORE_PREFIX = "kp:auth:revoke_before:";

    private final StringRedisTemplate stringRedisTemplate;
    private final JwtProperties jwtProperties;

    public void blacklistToken(String jti, long remainingSeconds) {
        if (!StringUtils.hasText(jti) || remainingSeconds <= 0) {
            return;
        }
        stringRedisTemplate.opsForValue().set(
                BLACKLIST_PREFIX + jti,
                "1",
                Duration.ofSeconds(remainingSeconds)
        );
    }

    public boolean isBlacklisted(String jti) {
        if (!StringUtils.hasText(jti)) {
            return false;
        }
        return Boolean.TRUE.equals(stringRedisTemplate.hasKey(BLACKLIST_PREFIX + jti));
    }

    public void revokeAllUserTokens(Long userId) {
        if (userId == null) {
            return;
        }
        long ttlHours = Math.max(1L, jwtProperties.getExpireHours());
        stringRedisTemplate.opsForValue().set(
                REVOKE_BEFORE_PREFIX + userId,
                String.valueOf(Instant.now().getEpochSecond()),
                Duration.ofHours(ttlHours)
        );
    }

    public boolean isRevokedBefore(Long userId, Date issuedAt) {
        if (userId == null || issuedAt == null) {
            return false;
        }
        String raw = stringRedisTemplate.opsForValue().get(REVOKE_BEFORE_PREFIX + userId);
        if (!StringUtils.hasText(raw)) {
            return false;
        }
        try {
            long revokeEpochSec = Long.parseLong(raw.trim());
            long issuedEpochSec = issuedAt.getTime() / 1000L;
            return issuedEpochSec <= revokeEpochSec;
        } catch (NumberFormatException ex) {
            return false;
        }
    }
}
