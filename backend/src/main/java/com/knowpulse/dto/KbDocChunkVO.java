package com.knowpulse.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class KbDocChunkVO {
    private Long id;
    private Long docId;
    private Integer chunkIndex;
    private String content;
    private Integer charCount;
    private String vectorId;
    private LocalDateTime createdAt;
}
