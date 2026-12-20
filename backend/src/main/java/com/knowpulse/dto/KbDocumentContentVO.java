package com.knowpulse.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class KbDocumentContentVO {
    private Long id;
    private Long kbId;
    private String kbName;
    private String fileName;
    private String fileType;
    private Long fileSize;
    private Integer chunkCount;
    private LocalDateTime createdAt;
    private String fullContent;
    private List<KbDocChunkVO> chunks;
}
