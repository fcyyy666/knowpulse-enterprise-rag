package com.knowpulse.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class UpdateProfileRequest {

    @NotBlank(message = "姓名/昵称不能为空")
    @Size(max = 32, message = "姓名/昵称长度不能超过 32 位")
    private String nickname;

    @Email(message = "邮箱格式不正确")
    private String email;
}
