package com.knowpulse.dto;

import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class UpdateSessionRequest {
    @Size(max = 128, message = "会话标题不能超过 128 个字符")
    private String title;

    private Long kbId;

    /**
     * 为 true 时将按 kbId 更新检索范围（允许置为 null 切回全部知识库）
     */
    private Boolean updateKb;
}
