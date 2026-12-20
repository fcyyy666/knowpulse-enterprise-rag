package com.knowpulse.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.knowpulse.entity.ApiUsageLog;
import lombok.Data;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

public interface ApiUsageLogMapper extends BaseMapper<ApiUsageLog> {

    @Data
    class UsageSummaryRow {
        private Long totalCalls;
        private Long todayCalls;
        private Long successCalls;
        private Long cacheHitCalls;
        private Long totalTokens;
        private Long promptTokens;
        private Long completionTokens;
        private Integer avgLatencyMs;
    }

    @Data
    class DailyUsageRow {
        private String statDate;
        private Long totalCalls;
        private Long cacheHitCalls;
        private Long totalTokens;
        private Integer avgLatencyMs;
    }

    @Select("""
            SELECT
              COUNT(*) AS totalCalls,
              COALESCE(SUM(CASE WHEN created_at >= #{todayStart} THEN 1 ELSE 0 END), 0) AS todayCalls,
              COALESCE(SUM(CASE WHEN success = 1 THEN 1 ELSE 0 END), 0) AS successCalls,
              COALESCE(SUM(CASE WHEN cache_hit = 1 THEN 1 ELSE 0 END), 0) AS cacheHitCalls,
              COALESCE(SUM(total_tokens), 0) AS totalTokens,
              COALESCE(SUM(prompt_tokens), 0) AS promptTokens,
              COALESCE(SUM(completion_tokens), 0) AS completionTokens,
              COALESCE(ROUND(AVG(CASE WHEN success = 1 THEN latency_ms ELSE NULL END)), 0) AS avgLatencyMs
            FROM api_usage_log
            """)
    UsageSummaryRow selectUsageSummary(@Param("todayStart") LocalDateTime todayStart);

    @Select("""
            SELECT
              DATE_FORMAT(created_at, '%Y-%m-%d') AS statDate,
              COUNT(*) AS totalCalls,
              COALESCE(SUM(CASE WHEN cache_hit = 1 THEN 1 ELSE 0 END), 0) AS cacheHitCalls,
              COALESCE(SUM(total_tokens), 0) AS totalTokens,
              COALESCE(ROUND(AVG(CASE WHEN success = 1 THEN latency_ms ELSE NULL END)), 0) AS avgLatencyMs
            FROM api_usage_log
            WHERE created_at >= #{startTime}
            GROUP BY DATE_FORMAT(created_at, '%Y-%m-%d')
            ORDER BY statDate ASC
            """)
    List<DailyUsageRow> selectDailyTrends(@Param("startTime") LocalDateTime startTime);
}
