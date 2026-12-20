package com.knowpulse.dto;

import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class CreateSessionRequest {
    private Long kbId;

    @Size(max = 128, message = "会话标题不能超过 128 个字符")
    private String title;
}
