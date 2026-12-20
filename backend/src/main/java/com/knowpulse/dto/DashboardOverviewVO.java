package com.knowpulse.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DashboardOverviewVO {
    private long totalKbs;
    private long totalDocs;
    private long completedDocs;
    private long totalChunks;
    private long totalUsers;

    private long totalCalls;
    private long todayCalls;
    private long successCalls;
    private long cacheHitCalls;
    private double cacheHitRate;
    private double successRate;

    private long totalTokens;
    private long promptTokens;
    private long completionTokens;
    private int avgLatencyMs;

    private long totalFeedback;
    private long positiveFeedback;
    private long negativeFeedback;
    private long pendingFeedback;
    private double satisfactionRate;
}
