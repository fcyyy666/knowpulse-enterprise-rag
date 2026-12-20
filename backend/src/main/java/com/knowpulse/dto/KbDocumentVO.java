package com.knowpulse.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class KbDocumentVO {
    private Long id;
    private Long kbId;
    private String kbName;
    private String fileName;
    private String fileType;
    private Long fileSize;
    private String parseStatus;
    private Integer chunkCount;
    private String errorMsg;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public KbDocumentVO(Long id, Long kbId, String fileName, String fileType, Long fileSize,
                        String parseStatus, Integer chunkCount, String errorMsg,
                        LocalDateTime createdAt, LocalDateTime updatedAt) {
        this(id, kbId, null, fileName, fileType, fileSize, parseStatus, chunkCount, errorMsg, createdAt, updatedAt);
    }
}
