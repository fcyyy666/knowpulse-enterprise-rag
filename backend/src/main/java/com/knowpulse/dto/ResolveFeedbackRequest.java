package com.knowpulse.dto;

import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ResolveFeedbackRequest {

    @Size(max = 500, message = "处理说明不能超过 500 字")
    private String handleRemark;
}
