package com.knowpulse.dto;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
public class ChatMessageVO {
    private Long id;
    private Long sessionId;
    private String role;
    private String content;
    private List<CitationVO> citations;
    private Integer promptTokens;
    private Integer completionTokens;
    private Integer latencyMs;
    private Integer cacheHit;
    private Integer feedbackRating;
    private String feedbackComment;
    private Boolean favorited;
    private LocalDateTime createdAt;
}
