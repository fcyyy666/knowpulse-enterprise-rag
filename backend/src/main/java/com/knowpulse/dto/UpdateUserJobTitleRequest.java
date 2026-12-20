package com.knowpulse.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class UpdateUserJobTitleRequest {

    @NotBlank(message = "职务不能为空")
    @Size(max = 64, message = "职务长度不能超过 64 位")
    private String jobTitle;
}
