package com.knowpulse.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class ChatSessionVO {
    private Long id;
    private Long kbId;
    private String kbName;
    private String title;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
