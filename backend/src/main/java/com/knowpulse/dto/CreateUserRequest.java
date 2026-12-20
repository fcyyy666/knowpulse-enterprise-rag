package com.knowpulse.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class CreateUserRequest {

    @NotBlank(message = "用户名不能为空")
    @Size(min = 3, max = 32, message = "用户名长度需在 3~32 位之间")
    @Pattern(regexp = "^[A-Za-z0-9_]+$", message = "用户名仅支持字母、数字和下划线")
    private String username;

    @NotBlank(message = "初始密码不能为空")
    @Size(min = 6, max = 64, message = "密码长度需在 6~64 位之间")
    @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d).{6,64}$", message = "密码须同时包含字母和数字")
    private String password;

    @NotBlank(message = "真实姓名不能为空")
    @Size(max = 64, message = "姓名长度不能超过 64 位")
    private String nickname;

    @Size(max = 64, message = "所属部门长度不能超过 64 位")
    private String department;

    @Size(max = 64, message = "职务长度不能超过 64 位")
    private String jobTitle;

    @Email(message = "邮箱格式不正确")
    @Size(max = 128, message = "邮箱长度不能超过 128 位")
    private String email;

    private String role;
}
