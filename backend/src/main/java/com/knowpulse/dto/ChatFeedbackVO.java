package com.knowpulse.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class ChatFeedbackVO {
    private Long id;
    private Long messageId;
    private Long sessionId;
    private Long userId;
    private String username;
    private String question;
    private String answerExcerpt;
    private Integer rating;
    private String comment;
    private Integer status;
    private String handleRemark;
    private LocalDateTime createdAt;
}
