package com.knowpulse.rag.governance;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.knowpulse.dto.CitationVO;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * 热点问答 Redis 缓存服务：对首轮（无历史上下文）高频提问缓存答案与引用来源，节省 DeepSeek Token。
 */
@Slf4j
@Service
public class HotQaCacheService {

    public static final String KEY_PREFIX = "kp:cache:qa:";

    private final StringRedisTemplate stringRedisTemplate;
    private final ObjectMapper objectMapper;

    @Value("${knowpulse.governance.hot-cache-enabled:true}")
    private boolean hotCacheEnabled = true;

    @Value("${knowpulse.governance.hot-cache-ttl-minutes:30}")
    private long hotCacheTtlMinutes = 30;

    public HotQaCacheService(StringRedisTemplate stringRedisTemplate, ObjectMapper objectMapper) {
        this.stringRedisTemplate = stringRedisTemplate;
        this.objectMapper = objectMapper;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CachedQaEntry {
        private String answer;
        private List<CitationVO> citations;
        private long cachedAt;
    }

    public static String normalizeQuestion(String raw) {
        if (raw == null) {
            return "";
        }
        String normalized = raw.trim()
                .toLowerCase(Locale.ROOT)
                .replaceAll("\\s+", " ")
                .replaceAll("[？?。\\.！!，,；;]+$", "")
                .trim();
        return normalized;
    }

    public static String buildCacheKey(Long kbId, String question) {
        return buildCacheKey(kbId, null, question);
    }

    public static String buildCacheKey(Long kbId, String permScope, String question) {
        String kbScope = kbId == null ? "all" : String.valueOf(kbId);
        String normalized = normalizeQuestion(question);
        if (StringUtils.hasText(permScope)) {
            return KEY_PREFIX + kbScope + ":" + permScope.trim() + ":" + sha256Hex(normalized);
        }
        return KEY_PREFIX + kbScope + ":" + sha256Hex(normalized);
    }

    public Optional<CachedQaEntry> get(Long kbId, String question) {
        return get(kbId, null, question);
    }

    public Optional<CachedQaEntry> get(Long kbId, String permScope, String question) {
        if (!hotCacheEnabled || !StringUtils.hasText(question)) {
            return Optional.empty();
        }
        String key = buildCacheKey(kbId, permScope, question);
        try {
            String json = stringRedisTemplate.opsForValue().get(key);
            if (!StringUtils.hasText(json)) {
                return Optional.empty();
            }
            CachedQaEntry entry = objectMapper.readValue(json, CachedQaEntry.class);
            if (entry == null || !StringUtils.hasText(entry.getAnswer())) {
                return Optional.empty();
            }
            if (entry.getCitations() == null) {
                entry.setCitations(List.of());
            }
            return Optional.of(entry);
        } catch (Exception ex) {
            log.warn("Hot QA cache read failed key={}: {}", key, ex.getMessage());
            return Optional.empty();
        }
    }

    public void put(Long kbId, String question, String answer, List<CitationVO> citations) {
        put(kbId, null, question, answer, citations);
    }

    public void put(Long kbId, String permScope, String question, String answer, List<CitationVO> citations) {
        if (!hotCacheEnabled || !StringUtils.hasText(question) || !StringUtils.hasText(answer)) {
            return;
        }
        String key = buildCacheKey(kbId, permScope, question);
        try {
            CachedQaEntry entry = new CachedQaEntry(
                    answer,
                    citations == null ? List.of() : citations,
                    System.currentTimeMillis()
            );
            String json = objectMapper.writeValueAsString(entry);
            Duration ttl = Duration.ofMinutes(Math.max(1L, hotCacheTtlMinutes));
            stringRedisTemplate.opsForValue().set(key, json, ttl);
            log.debug("Hot QA cache stored key={}, ttl={}m", key, ttl.toMinutes());
        } catch (Exception ex) {
            log.warn("Hot QA cache write failed key={}: {}", key, ex.getMessage());
        }
    }

    public void evictByKbId(Long kbId) {
        if (kbId != null) {
            evictByPattern(KEY_PREFIX + kbId + ":*");
        }
        evictByPattern(KEY_PREFIX + "all:*");
    }

    public void evictAll() {
        evictByPattern(KEY_PREFIX + "*");
    }

    private void evictByPattern(String pattern) {
        try {
            List<String> batch = new ArrayList<>(100);
            int totalDeleted = 0;
            ScanOptions options = ScanOptions.scanOptions().match(pattern).count(200).build();
            try (Cursor<String> cursor = stringRedisTemplate.scan(options)) {
                while (cursor.hasNext()) {
                    batch.add(cursor.next());
                    if (batch.size() >= 100) {
                        stringRedisTemplate.delete(batch);
                        totalDeleted += batch.size();
                        batch.clear();
                    }
                }
            }
            if (!batch.isEmpty()) {
                stringRedisTemplate.delete(batch);
                totalDeleted += batch.size();
            }
            if (totalDeleted > 0) {
                log.info("Evicted {} hot QA cache entries for pattern='{}'", totalDeleted, pattern);
            }
        } catch (Exception ex) {
            log.warn("Hot QA cache eviction failed for pattern='{}': {}", pattern, ex.getMessage());
        }
    }

    private static String sha256Hex(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", ex);
        }
    }

    void configureForTest(boolean enabled, long ttlMinutes) {
        this.hotCacheEnabled = enabled;
        this.hotCacheTtlMinutes = ttlMinutes;
    }
}
