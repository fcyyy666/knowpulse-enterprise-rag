package com.knowpulse.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ChatFavoriteVO {
    private Long id;
    private Long sessionId;
    private Long messageId;
    private String question;
    private String answerPreview;
    private LocalDateTime createdAt;
}
