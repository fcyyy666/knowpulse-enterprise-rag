package com.knowpulse.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class UpdateProfileRequest {

    @NotBlank(message = "姓名不能为空")
    @Size(max = 32, message = "姓名长度不能超过 32 位")
    private String nickname;

    @Size(max = 64, message = "职务长度不能超过 64 位")
    private String jobTitle;

    @Email(message = "邮箱格式不正确")
    private String email;
}
