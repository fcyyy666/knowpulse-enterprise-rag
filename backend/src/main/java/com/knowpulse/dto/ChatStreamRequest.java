package com.knowpulse.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ChatStreamRequest {
    private Long sessionId;

    /**
     * 可选：NULL 表示检索全部知识库
     */
    private Long kbId;

    @NotBlank(message = "提问内容不能为空")
    @Size(max = 2000, message = "提问内容不能超过 2000 个字符")
    private String question;
}
