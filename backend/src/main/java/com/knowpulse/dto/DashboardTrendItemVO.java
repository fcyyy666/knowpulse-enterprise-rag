package com.knowpulse.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DashboardTrendItemVO {
    private String date;
    private String label;
    private long totalCalls;
    private long cacheHitCalls;
    private long totalTokens;
    private int avgLatencyMs;
}
