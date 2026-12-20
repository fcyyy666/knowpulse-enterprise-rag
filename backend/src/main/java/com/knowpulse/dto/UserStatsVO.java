package com.knowpulse.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class UserStatsVO {
    private long sessionCount;
    private long questionCount;
    private long favoriteCount;
    private long feedbackCount;
    private long resolvedFeedbackCount;
}
