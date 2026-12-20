package com.knowpulse.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("kb_doc_chunk")
public class KbDocChunk {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long kbId;
    private Long docId;
    private Integer chunkIndex;
    private String content;
    private Integer charCount;
    private String vectorId;
    private LocalDateTime createdAt;
}
