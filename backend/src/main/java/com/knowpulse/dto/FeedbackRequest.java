package com.knowpulse.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class FeedbackRequest {
    @NotNull(message = "评分不能为空")
    private Integer rating;

    @Size(max = 500, message = "反馈备注不能超过 500 个字符")
    private String comment;
}
