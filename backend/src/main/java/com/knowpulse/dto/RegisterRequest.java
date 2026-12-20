package com.knowpulse.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class RegisterRequest {

    @NotBlank(message = "用户名不能为空")
    @Size(min = 3, max = 32, message = "用户名长度需在 3~32 位之间")
    private String username;

    @NotBlank(message = "密码不能为空")
    @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d).{6,64}$", message = "密码需包含字母和数字，长度 6~64 位")
    private String password;

    @NotBlank(message = "姓名不能为空")
    @Size(max = 32, message = "姓名长度不能超过 32 位")
    private String nickname;

    @Size(max = 64, message = "职务长度不能超过 64 位")
    private String jobTitle;

    @Email(message = "邮箱格式不正确")
    private String email;

    private String department;

    private String captchaKey;

    private String captchaCode;

    private String adminInviteCode;
}
