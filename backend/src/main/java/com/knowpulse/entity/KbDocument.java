package com.knowpulse.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("kb_document")
public class KbDocument {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long kbId;
    private String fileName;
    private String fileType;
    private Long fileSize;
    private String minioBucket;
    private String minioObjectKey;
    private String parseStatus;
    private Integer chunkCount;
    private String errorMsg;
    private Long uploaderId;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
