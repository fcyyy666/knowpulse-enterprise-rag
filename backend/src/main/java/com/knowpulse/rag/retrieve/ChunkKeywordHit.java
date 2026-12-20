package com.knowpulse.rag.retrieve;

import lombok.Data;

@Data
public class ChunkKeywordHit {
    private Long id;
    private Long kbId;
    private Long docId;
    private Integer chunkIndex;
    private String content;
    private String vectorId;
    private String fileName;
    private Double score;
}
