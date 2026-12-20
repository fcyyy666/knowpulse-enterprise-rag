package com.knowpulse.rag.governance;

import com.knowpulse.common.BusinessException;
import com.knowpulse.common.ErrorCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

/**
 * 基于 Redis ZSET + Lua 脚本的滑动窗口限流服务（原子性保障）。
 */
@Slf4j
@Service
public class RateLimitService {

    public static final String KEY_PREFIX = "kp:rl:chat:";

    private static final String SLIDING_WINDOW_LUA = """
            local key = KEYS[1]
            local now = tonumber(ARGV[1])
            local windowMs = tonumber(ARGV[2])
            local limit = tonumber(ARGV[3])
            local member = ARGV[4]
            redis.call('ZREMRANGEBYSCORE', key, 0, now - windowMs)
            local count = redis.call('ZCARD', key)
            if count >= limit then
              return 0
            end
            redis.call('ZADD', key, now, member)
            redis.call('PEXPIRE', key, windowMs)
            return 1
            """;

    private final StringRedisTemplate stringRedisTemplate;
    private final DefaultRedisScript<Long> slidingWindowScript;

    @Value("${knowpulse.governance.rate-limit-enabled:true}")
    private boolean rateLimitEnabled = true;

    @Value("${knowpulse.governance.rate-limit-window-seconds:60}")
    private int windowSeconds = 60;

    @Value("${knowpulse.governance.rate-limit-max-requests:15}")
    private int maxRequests = 15;

    public RateLimitService(StringRedisTemplate stringRedisTemplate) {
        this.stringRedisTemplate = stringRedisTemplate;
        this.slidingWindowScript = new DefaultRedisScript<>();
        this.slidingWindowScript.setScriptText(SLIDING_WINDOW_LUA);
        this.slidingWindowScript.setResultType(Long.class);
    }

    public void checkChatRateLimit(Long userId) {
        if (!rateLimitEnabled || userId == null) {
            return;
        }
        String key = KEY_PREFIX + userId;
        long now = System.currentTimeMillis();
        long windowMs = Math.max(1, windowSeconds) * 1000L;
        int limit = Math.max(1, maxRequests);
        String member = now + "-" + UUID.randomUUID();

        Long allowed;
        try {
            allowed = stringRedisTemplate.execute(
                    slidingWindowScript,
                    List.of(key),
                    String.valueOf(now),
                    String.valueOf(windowMs),
                    String.valueOf(limit),
                    member
            );
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            // Redis 短暂故障时 fail-open，避免阻断正常问答
            log.warn("Rate limit check failed open for userId={}: {}", userId, ex.getMessage());
            return;
        }

        if (allowed != null && allowed == 0L) {
            log.info("Rate limit exceeded for userId={} (limit={}/{}s)", userId, limit, windowSeconds);
            throw new BusinessException(ErrorCode.RATE_LIMIT_EXCEEDED);
        }
    }

    void configureForTest(boolean enabled, int windowSeconds, int maxRequests) {
        this.rateLimitEnabled = enabled;
        this.windowSeconds = windowSeconds;
        this.maxRequests = maxRequests;
    }
}
