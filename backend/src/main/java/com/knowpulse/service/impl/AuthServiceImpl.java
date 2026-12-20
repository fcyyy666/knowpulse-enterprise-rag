package com.knowpulse.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.knowpulse.common.BusinessException;
import com.knowpulse.common.DepartmentConstants;
import com.knowpulse.common.ErrorCode;
import com.knowpulse.dto.AuthResponse;
import com.knowpulse.dto.LoginRequest;
import com.knowpulse.dto.RegisterRequest;
import com.knowpulse.dto.UserInfoVO;
import com.knowpulse.entity.SysUser;
import com.knowpulse.mapper.SysUserMapper;
import com.knowpulse.security.CaptchaService;
import com.knowpulse.security.JwtUtil;
import com.knowpulse.security.LoginProtectionService;
import com.knowpulse.security.PasswordUtil;
import com.knowpulse.security.TokenBlacklistService;
import com.knowpulse.security.UserContext;
import com.knowpulse.service.AuditLogService;
import com.knowpulse.service.AuthService;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private static final String BEARER_PREFIX = "Bearer ";

    private final SysUserMapper sysUserMapper;
    private final JwtUtil jwtUtil;
    private final CaptchaService captchaService;
    private final LoginProtectionService loginProtectionService;
    private final TokenBlacklistService tokenBlacklistService;
    private final AuditLogService auditLogService;

    @Override
    public AuthResponse login(LoginRequest request, HttpServletRequest httpRequest) {
        String username = request.getUsername().trim();
        if (!captchaService.verifyAndConsume(request.getCaptchaKey(), request.getCaptchaCode())) {
            auditLogService.log(null, username, "AUTH", "LOGIN_FAIL", "USER", username,
                    "图形验证码错误或已过期", httpRequest, false);
            throw new BusinessException(ErrorCode.CAPTCHA_INVALID);
        }

        try {
            loginProtectionService.assertNotLocked(username);
        } catch (BusinessException ex) {
            auditLogService.log(null, username, "AUTH", "LOGIN_FAIL", "USER", username,
                    ex.getMessage(), httpRequest, false);
            throw ex;
        }

        SysUser user = sysUserMapper.selectOne(
                new LambdaQueryWrapper<SysUser>().eq(SysUser::getUsername, username));
        if (user == null || !PasswordUtil.matches(request.getPassword(), user.getPasswordHash())) {
            BusinessException failEx = loginProtectionService.recordFailure(username);
            auditLogService.log(user == null ? null : user.getId(), username, "AUTH", "LOGIN_FAIL",
                    "USER", username, failEx.getMessage(), httpRequest, false);
            throw failEx;
        }
        if (user.getStatus() == null || user.getStatus() != 1) {
            auditLogService.log(user.getId(), user.getUsername(), "AUTH", "LOGIN_FAIL",
                    "USER", String.valueOf(user.getId()), "账号已被禁用", httpRequest, false);
            throw new BusinessException(ErrorCode.USER_DISABLED);
        }

        loginProtectionService.clearFailures(username);
        String token = jwtUtil.generateToken(user.getId(), user.getUsername(), user.getRole());
        auditLogService.log(user.getId(), user.getUsername(), "AUTH", "LOGIN",
                "USER", String.valueOf(user.getId()),
                "登录成功（" + DepartmentConstants.normalize(user.getDepartment()) + "）", httpRequest, true);
        return new AuthResponse(token, toVO(user));
    }

    @Override
    public AuthResponse register(RegisterRequest request, HttpServletRequest httpRequest) {
        String username = request.getUsername().trim();
        if (!captchaService.verifyAndConsume(request.getCaptchaKey(), request.getCaptchaCode())) {
            throw new BusinessException(ErrorCode.CAPTCHA_INVALID);
        }

        Long count = sysUserMapper.selectCount(
                new LambdaQueryWrapper<SysUser>().eq(SysUser::getUsername, username));
        if (count != null && count > 0) {
            throw new BusinessException(ErrorCode.USERNAME_EXISTS);
        }

        String department = DepartmentConstants.normalizeForEmployee(request.getDepartment());
        SysUser user = new SysUser();
        user.setUsername(username);
        user.setPasswordHash(PasswordUtil.encode(request.getPassword()));
        user.setNickname(request.getNickname().trim());
        user.setEmail(StringUtils.hasText(request.getEmail()) ? request.getEmail().trim() : null);
        user.setRole("USER");
        user.setDepartment(department);
        user.setStatus(1);
        sysUserMapper.insert(user);

        SysUser saved = sysUserMapper.selectById(user.getId());
        String token = jwtUtil.generateToken(saved.getId(), saved.getUsername(), saved.getRole());
        auditLogService.log(saved.getId(), saved.getUsername(), "AUTH", "REGISTER",
                "USER", String.valueOf(saved.getId()),
                "注册员工账号，部门：" + department, httpRequest, true);
        return new AuthResponse(token, toVO(saved));
    }

    @Override
    public void logout(HttpServletRequest httpRequest) {
        UserContext.LoginUser current = UserContext.get();
        String authHeader = httpRequest != null ? httpRequest.getHeader("Authorization") : null;
        if (StringUtils.hasText(authHeader) && authHeader.startsWith(BEARER_PREFIX)) {
            String token = authHeader.substring(BEARER_PREFIX.length()).trim();
            try {
                Claims claims = jwtUtil.parseToken(token);
                tokenBlacklistService.blacklistToken(claims.getId(), jwtUtil.getRemainingSeconds(claims));
            } catch (JwtException | IllegalArgumentException ignored) {
            }
        }
        if (current != null) {
            auditLogService.log(current.getUserId(), current.getUsername(), "AUTH", "LOGOUT",
                    "USER", String.valueOf(current.getUserId()), "主动退出登录", httpRequest, true);
        }
    }

    @Override
    public UserInfoVO getCurrentUser(Long userId) {
        SysUser user = sysUserMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(ErrorCode.USER_NOT_FOUND);
        }
        return toVO(user);
    }

    public static UserInfoVO toVO(SysUser user) {
        String dept = "ADMIN".equalsIgnoreCase(user.getRole()) && !StringUtils.hasText(user.getDepartment())
                ? DepartmentConstants.ADMIN_DEPARTMENT
                : DepartmentConstants.normalize(user.getDepartment());
        return new UserInfoVO(
                user.getId(),
                user.getUsername(),
                user.getNickname(),
                user.getEmail(),
                user.getRole(),
                dept,
                user.getStatus(),
                user.getCreatedAt()
        );
    }
}
