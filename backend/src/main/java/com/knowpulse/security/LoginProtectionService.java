package com.knowpulse.security;

import com.knowpulse.common.BusinessException;
import com.knowpulse.common.ErrorCode;
import com.knowpulse.config.SecurityProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

@Service
@RequiredArgsConstructor
public class LoginProtectionService {

    private static final String FAIL_PREFIX = "kp:auth:fail:";
    private static final String LOCK_PREFIX = "kp:auth:lock:";

    private final StringRedisTemplate stringRedisTemplate;
    private final SecurityProperties securityProperties;

    public void assertNotLocked(String username) {
        String key = LOCK_PREFIX + normalize(username);
        Boolean locked = stringRedisTemplate.hasKey(key);
        if (Boolean.TRUE.equals(locked)) {
            Long ttlSeconds = stringRedisTemplate.getExpire(key, TimeUnit.SECONDS);
            long minutes = (ttlSeconds == null || ttlSeconds <= 0)
                    ? securityProperties.getLockoutMinutes()
                    : (ttlSeconds + 59) / 60;
            throw new BusinessException(
                    ErrorCode.ACCOUNT_LOCKED.getCode(),
                    String.format("连续密码错误过多，账号已临时锁定，请 %d 分钟后再试", minutes)
            );
        }
    }

    public BusinessException recordFailure(String username) {
        String norm = normalize(username);
        String failKey = FAIL_PREFIX + norm;
        Long count = stringRedisTemplate.opsForValue().increment(failKey);
        int lockMinutes = Math.max(1, securityProperties.getLockoutMinutes());
        int maxFailures = Math.max(1, securityProperties.getMaxLoginFailures());
        stringRedisTemplate.expire(failKey, Duration.ofMinutes(lockMinutes));

        long current = count == null ? 1L : count;
        if (current >= maxFailures) {
            stringRedisTemplate.opsForValue().set(LOCK_PREFIX + norm, "1", Duration.ofMinutes(lockMinutes));
            stringRedisTemplate.delete(failKey);
            return new BusinessException(
                    ErrorCode.ACCOUNT_LOCKED.getCode(),
                    String.format("连续密码错误 %d 次，账号已锁定 %d 分钟", maxFailures, lockMinutes)
            );
        }
        long remaining = maxFailures - current;
        return new BusinessException(
                ErrorCode.USERNAME_OR_PASSWORD_ERROR.getCode(),
                String.format("用户名或密码错误（还剩 %d 次尝试机会）", remaining)
        );
    }

    public void clearFailures(String username) {
        String norm = normalize(username);
        stringRedisTemplate.delete(FAIL_PREFIX + norm);
        stringRedisTemplate.delete(LOCK_PREFIX + norm);
    }

    private String normalize(String username) {
        return username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
    }
}
