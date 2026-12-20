package com.knowpulse.rag.governance;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.knowpulse.common.BusinessException;
import com.knowpulse.common.ErrorCode;
import com.knowpulse.dto.CitationVO;
import com.knowpulse.dto.DashboardOverviewVO;
import com.knowpulse.dto.DashboardTrendItemVO;
import com.knowpulse.mapper.ApiUsageLogMapper;
import com.knowpulse.mapper.ChatFeedbackMapper;
import com.knowpulse.mapper.ChatMessageMapper;
import com.knowpulse.mapper.KbBaseMapper;
import com.knowpulse.mapper.KbDocChunkMapper;
import com.knowpulse.mapper.KbDocumentMapper;
import com.knowpulse.mapper.SysUserMapper;
import com.knowpulse.service.impl.AdminDashboardServiceImpl;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;

import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GovernanceTest {

    @Test
    void testNormalizeAndBuildCacheKey() {
        assertEquals("差旅一线城市 住宿报销上限是多少",
                HotQaCacheService.normalizeQuestion("  差旅一线城市   住宿报销上限是多少？？  "));
        String keyAll1 = HotQaCacheService.buildCacheKey(null, "FullGC 怎么排查?");
        String keyAll2 = HotQaCacheService.buildCacheKey(null, "  fullgc 怎么排查。 ");
        String keyKb2 = HotQaCacheService.buildCacheKey(2L, "FullGC 怎么排查?");

        assertEquals(keyAll1, keyAll2);
        assertTrue(keyAll1.startsWith("kp:cache:qa:all:"));
        assertTrue(keyKb2.startsWith("kp:cache:qa:2:"));
        assertNotEquals(keyAll1, keyKb2);
    }

    @Test
    @SuppressWarnings("unchecked")
    void testHotQaCachePutGetAndDisabled() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> valueOps = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(valueOps);

        AtomicReference<String> storedJson = new AtomicReference<>();
        doAnswer(inv -> {
            storedJson.set(inv.getArgument(1));
            return null;
        }).when(valueOps).set(anyString(), anyString(), any(Duration.class));
        when(valueOps.get(anyString())).thenAnswer(inv -> storedJson.get());

        HotQaCacheService cache = new HotQaCacheService(redis, new ObjectMapper());
        cache.configureForTest(true, 30);

        List<CitationVO> citations = List.of(CitationVO.builder()
                .index(1).docId(1L).kbId(1L).fileName("员工手册.md")
                .chunkId(10L).chunkIndex(0).excerpt("摘要").content("全文").score(0.81).hitSource("HYBRID")
                .build());
        cache.put(1L, "年假有多少天？", "入职满一年享有 5 天带薪年假 [1]。", citations);

        Optional<HotQaCacheService.CachedQaEntry> hit = cache.get(1L, "年假有多少天?");
        assertTrue(hit.isPresent());
        assertEquals("入职满一年享有 5 天带薪年假 [1]。", hit.get().getAnswer());
        assertEquals(1, hit.get().getCitations().size());
        assertEquals("员工手册.md", hit.get().getCitations().get(0).getFileName());

        cache.configureForTest(false, 30);
        assertTrue(cache.get(1L, "年假有多少天?").isEmpty());
    }

    @Test
    @SuppressWarnings("unchecked")
    void testRateLimitAllowsWithinQuotaRejectsWhenExceededAndFailsOpen() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        RateLimitService limiter = new RateLimitService(redis);
        limiter.configureForTest(true, 60, 15);

        when(redis.execute(any(RedisScript.class), anyList(), any(), any(), any(), any()))
                .thenReturn(1L);
        assertDoesNotThrow(() -> limiter.checkChatRateLimit(1L));

        when(redis.execute(any(RedisScript.class), anyList(), any(), any(), any(), any()))
                .thenReturn(0L);
        BusinessException ex = assertThrows(BusinessException.class, () -> limiter.checkChatRateLimit(1L));
        assertEquals(ErrorCode.RATE_LIMIT_EXCEEDED.getCode(), ex.getCode());

        when(redis.execute(any(RedisScript.class), anyList(), any(), any(), any(), any()))
                .thenThrow(new RuntimeException("Redis down"));
        assertDoesNotThrow(() -> limiter.checkChatRateLimit(1L));
    }

    @Test
    void testDashboardTrendsZeroFillsMissingDaysAndComputesRates() {
        KbBaseMapper kbBaseMapper = mock(KbBaseMapper.class);
        KbDocumentMapper kbDocMapper = mock(KbDocumentMapper.class);
        KbDocChunkMapper kbChunkMapper = mock(KbDocChunkMapper.class);
        SysUserMapper sysUserMapper = mock(SysUserMapper.class);
        ChatFeedbackMapper feedbackMapper = mock(ChatFeedbackMapper.class);
        ApiUsageLogMapper usageLogMapper = mock(ApiUsageLogMapper.class);

        String todayStr = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd"));
        ApiUsageLogMapper.DailyUsageRow todayRow = new ApiUsageLogMapper.DailyUsageRow();
        todayRow.setStatDate(todayStr);
        todayRow.setTotalCalls(5L);
        todayRow.setCacheHitCalls(2L);
        todayRow.setTotalTokens(1200L);
        todayRow.setAvgLatencyMs(640);
        when(usageLogMapper.selectDailyTrends(any())).thenReturn(List.of(todayRow));

        ApiUsageLogMapper.UsageSummaryRow summary = new ApiUsageLogMapper.UsageSummaryRow();
        summary.setTotalCalls(10L);
        summary.setTodayCalls(5L);
        summary.setSuccessCalls(9L);
        summary.setCacheHitCalls(3L);
        summary.setTotalTokens(4500L);
        summary.setPromptTokens(3000L);
        summary.setCompletionTokens(1500L);
        summary.setAvgLatencyMs(720);
        when(usageLogMapper.selectUsageSummary(any())).thenReturn(summary);

        when(kbBaseMapper.selectCount(any())).thenReturn(2L);
        when(kbDocMapper.selectCount(any())).thenReturn(2L);
        when(kbChunkMapper.selectCount(any())).thenReturn(8L);
        when(sysUserMapper.selectCount(any())).thenReturn(2L);
        when(feedbackMapper.selectCount(any())).thenReturn(4L, 3L, 1L, 1L);

        AdminDashboardServiceImpl service = new AdminDashboardServiceImpl(
                kbBaseMapper, kbDocMapper, kbChunkMapper, sysUserMapper, feedbackMapper, usageLogMapper,
                mock(ChatMessageMapper.class), new ObjectMapper());

        List<DashboardTrendItemVO> trends = service.getTrends(7);
        assertEquals(7, trends.size());
        assertEquals(0L, trends.get(0).getTotalCalls());
        assertEquals(todayStr, trends.get(6).getDate());
        assertEquals(5L, trends.get(6).getTotalCalls());
        assertEquals(2L, trends.get(6).getCacheHitCalls());

        DashboardOverviewVO overview = service.getOverview();
        assertEquals(30.0, overview.getCacheHitRate(), 0.01);
        assertEquals(90.0, overview.getSuccessRate(), 0.01);
        assertEquals(75.0, overview.getSatisfactionRate(), 0.01);
        assertEquals(720, overview.getAvgLatencyMs());
    }
}
