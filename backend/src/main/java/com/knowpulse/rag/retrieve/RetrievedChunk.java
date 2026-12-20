package com.knowpulse.rag.retrieve;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RetrievedChunk {
    private Long chunkId;
    private Long docId;
    private Long kbId;
    private Integer chunkIndex;
    private String fileName;
    private String content;
    private double vectorScore;
    private double keywordScore;
    private double rrfScore;
    /**
     * HYBRID / VECTOR / KEYWORD
     */
    private String hitSource;
}
