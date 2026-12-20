package com.knowpulse.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class UpdateUserDepartmentRequest {

    @NotBlank(message = "所属部门不能为空")
    private String department;
}
