package com.knowpulse.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("chat_feedback")
public class ChatFeedback {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long messageId;
    private Long sessionId;
    private Long userId;
    private Integer rating;
    private String comment;
    private Integer status;
    private String handleRemark;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
