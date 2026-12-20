package com.knowpulse.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CitationVO {
    private Integer index;
    private Long docId;
    private Long kbId;
    private String fileName;
    private Long chunkId;
    private Integer chunkIndex;
    private String excerpt;
    private String content;
    private Double score;
    private String hitSource;
}
