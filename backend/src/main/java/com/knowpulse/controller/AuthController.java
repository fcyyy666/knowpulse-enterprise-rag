package com.knowpulse.controller;

import com.knowpulse.common.DepartmentConstants;
import com.knowpulse.common.Result;
import com.knowpulse.dto.AuthResponse;
import com.knowpulse.dto.CaptchaVO;
import com.knowpulse.dto.LoginRequest;
import com.knowpulse.dto.RegisterRequest;
import com.knowpulse.dto.UserInfoVO;
import com.knowpulse.security.CaptchaService;
import com.knowpulse.security.UserContext;
import com.knowpulse.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "认证鉴权")
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final CaptchaService captchaService;

    @Operation(summary = "获取图形验证码")
    @GetMapping("/captcha")
    public Result<CaptchaVO> captcha() {
        return Result.ok(captchaService.generate());
    }

    @Operation(summary = "获取企业标准部门列表")
    @GetMapping("/departments")
    public Result<List<String>> departments() {
        return Result.ok(DepartmentConstants.ALL);
    }

    @Operation(summary = "用户登录")
    @PostMapping("/login")
    public Result<AuthResponse> login(@Valid @RequestBody LoginRequest request, HttpServletRequest httpRequest) {
        return Result.ok(authService.login(request, httpRequest));
    }

    @Operation(summary = "用户注册（默认普通员工角色）")
    @PostMapping("/register")
    public Result<AuthResponse> register(@Valid @RequestBody RegisterRequest request, HttpServletRequest httpRequest) {
        return Result.ok(authService.register(request, httpRequest));
    }

    @Operation(summary = "退出登录并注销当前令牌")
    @PostMapping("/logout")
    public Result<Void> logout(HttpServletRequest httpRequest) {
        authService.logout(httpRequest);
        return Result.ok();
    }

    @Operation(summary = "获取当前登录用户信息")
    @GetMapping("/me")
    public Result<UserInfoVO> me() {
        return Result.ok(authService.getCurrentUser(UserContext.getUserId()));
    }
}
