package com.knowpulse;

import com.knowpulse.common.BusinessException;
import com.knowpulse.common.ErrorCode;
import com.knowpulse.config.JwtProperties;
import com.knowpulse.config.SecurityProperties;
import com.knowpulse.dto.CaptchaVO;
import com.knowpulse.security.CaptchaService;
import com.knowpulse.security.LoginProtectionService;
import com.knowpulse.security.TokenBlacklistService;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;

class Batch1SecurityTest {

    @SuppressWarnings("unchecked")
    private StringRedisTemplate mockRedis(Map<String, String> store) {
        StringRedisTemplate redis = Mockito.mock(StringRedisTemplate.class);
        ValueOperations<String, String> ops = Mockito.mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(ops);

        doAnswer(inv -> {
            store.put(inv.getArgument(0), inv.getArgument(1));
            return null;
        }).when(ops).set(anyString(), anyString(), any(Duration.class));

        when(ops.get(anyString())).thenAnswer(inv -> store.get(inv.getArgument(0)));
        when(ops.increment(anyString())).thenAnswer(inv -> {
            String k = inv.getArgument(0);
            long next = Long.parseLong(store.getOrDefault(k, "0")) + 1L;
            store.put(k, String.valueOf(next));
            return next;
        });
        when(redis.delete(anyString())).thenAnswer(inv -> store.remove(inv.getArgument(0)) != null);
        when(redis.hasKey(anyString())).thenAnswer(inv -> store.containsKey(inv.getArgument(0)));
        when(redis.getExpire(anyString(), any(TimeUnit.class))).thenReturn(600L);
        return redis;
    }

    @Test
    void captchaGeneratesVerifyCaseInsensitiveAndSingleUse() {
        Map<String, String> store = new ConcurrentHashMap<>();
        SecurityProperties props = new SecurityProperties();
        CaptchaService service = new CaptchaService(mockRedis(store), props);

        CaptchaVO vo = service.generate();
        assertNotNull(vo.getCaptchaKey());
        assertTrue(vo.getImageBase64().startsWith("data:image/png;base64,"));

        String expected = store.get("kp:auth:captcha:" + vo.getCaptchaKey());
        assertNotNull(expected);
        assertEquals(4, expected.length());

        // 大小写不敏感通过，且一次性消费
        assertTrue(service.verifyAndConsume(vo.getCaptchaKey(), expected.toUpperCase()));
        assertFalse(service.verifyAndConsume(vo.getCaptchaKey(), expected));

        // 错误验证码也会消费，防止重放
        CaptchaVO vo2 = service.generate();
        assertFalse(service.verifyAndConsume(vo2.getCaptchaKey(), "WRONG"));
        assertFalse(store.containsKey("kp:auth:captcha:" + vo2.getCaptchaKey()));
    }

    @Test
    void loginProtectionLocksAfterFiveFailuresAndClears() {
        Map<String, String> store = new ConcurrentHashMap<>();
        SecurityProperties props = new SecurityProperties();
        props.setMaxLoginFailures(5);
        props.setLockoutMinutes(15);
        LoginProtectionService service = new LoginProtectionService(mockRedis(store), props);

        for (int i = 1; i <= 4; i++) {
            BusinessException ex = service.recordFailure("dev_li");
            assertEquals(ErrorCode.USERNAME_OR_PASSWORD_ERROR.getCode(), ex.getCode());
            assertTrue(ex.getMessage().contains(String.valueOf(5 - i)));
        }

        BusinessException lockEx = service.recordFailure("dev_li");
        assertEquals(ErrorCode.ACCOUNT_LOCKED.getCode(), lockEx.getCode());

        BusinessException checkEx = assertThrows(BusinessException.class, () -> service.assertNotLocked("dev_li"));
        assertEquals(ErrorCode.ACCOUNT_LOCKED.getCode(), checkEx.getCode());

        service.clearFailures("dev_li");
        service.assertNotLocked("dev_li");
    }

    @Test
    void tokenBlacklistAndRevokeBeforeWorkAsExpected() {
        Map<String, String> store = new ConcurrentHashMap<>();
        JwtProperties jwtProps = new JwtProperties();
        jwtProps.setExpireHours(24);
        TokenBlacklistService service = new TokenBlacklistService(mockRedis(store), jwtProps);

        service.blacklistToken("jti-1", 120);
        assertTrue(service.isBlacklisted("jti-1"));
        assertFalse(service.isBlacklisted("jti-2"));

        service.revokeAllUserTokens(9L);
        assertTrue(service.isRevokedBefore(9L, Date.from(Instant.now().minusSeconds(10))));
        assertFalse(service.isRevokedBefore(9L, Date.from(Instant.now().plusSeconds(10))));
    }
}
