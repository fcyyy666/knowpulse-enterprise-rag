package com.knowpulse.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.knowpulse.common.BusinessException;
import com.knowpulse.common.DepartmentConstants;
import com.knowpulse.common.ErrorCode;
import com.knowpulse.config.SecurityProperties;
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

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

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
    private final SecurityProperties securityProperties;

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

        boolean registerAsAdmin = StringUtils.hasText(request.getAdminInviteCode());
        if (registerAsAdmin) {
            String expectedCode = securityProperties.getAdminInviteCode();
            String providedCode = request.getAdminInviteCode().trim();
            boolean validInvite = StringUtils.hasText(expectedCode)
                    && MessageDigest.isEqual(
                    expectedCode.trim().getBytes(StandardCharsets.UTF_8),
                    providedCode.getBytes(StandardCharsets.UTF_8));
            if (!validInvite) {
                auditLogService.log(null, username, "AUTH", "REGISTER_ADMIN_FAIL", "USER", username,
                        "管理员邀请码无效或未开启邀请码注册", httpRequest, false);
                throw new BusinessException(ErrorCode.BAD_REQUEST.getCode(), "管理员邀请码无效或未开启邀请码注册");
            }
        }

        String role = registerAsAdmin ? "ADMIN" : "USER";
        String department = registerAsAdmin
                ? DepartmentConstants.ADMIN_DEPARTMENT
                : DepartmentConstants.normalizeForEmployee(request.getDepartment());
        String jobTitle = StringUtils.hasText(request.getJobTitle())
                ? request.getJobTitle().trim()
                : resolveDefaultJobTitle(role, department);
        String employeeNo = generateNextEmployeeNo();

        SysUser user = new SysUser();
        user.setEmployeeNo(employeeNo);
        user.setUsername(username);
        user.setPasswordHash(PasswordUtil.encode(request.getPassword()));
        user.setNickname(request.getNickname().trim());
        user.setJobTitle(jobTitle);
        user.setEmail(StringUtils.hasText(request.getEmail()) ? request.getEmail().trim() : null);
        user.setRole(role);
        user.setDepartment(department);
        user.setStatus(1);
        sysUserMapper.insert(user);

        SysUser saved = sysUserMapper.selectById(user.getId());
        String token = jwtUtil.generateToken(saved.getId(), saved.getUsername(), saved.getRole());
        String auditMsg = registerAsAdmin
                ? "凭管理员邀请码注册系统管理员账号"
                : "注册员工账号，部门：" + department;
        auditLogService.log(saved.getId(), saved.getUsername(), "AUTH", "REGISTER",
                "USER", String.valueOf(saved.getId()), auditMsg, httpRequest, true);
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
        String empNo = StringUtils.hasText(user.getEmployeeNo())
                ? user.getEmployeeNo()
                : (user.getId() != null ? String.format("KP-%04d", 1000 + user.getId()) : "KP-1000");
        String jobTitle = StringUtils.hasText(user.getJobTitle())
                ? user.getJobTitle()
                : resolveDefaultJobTitle(user.getRole(), dept);
        return new UserInfoVO(
                user.getId(),
                empNo,
                user.getUsername(),
                user.getNickname(),
                jobTitle,
                user.getEmail(),
                user.getRole(),
                dept,
                user.getStatus(),
                user.getCreatedAt()
        );
    }

    private String generateNextEmployeeNo() {
        List<SysUser> users = sysUserMapper.selectList(
                new LambdaQueryWrapper<SysUser>().select(SysUser::getEmployeeNo));
        int maxNum = 1000;
        Pattern p = Pattern.compile("^KP-(\\d+)$");
        if (users != null) {
            for (SysUser u : users) {
                if (u != null && StringUtils.hasText(u.getEmployeeNo())) {
                    Matcher m = p.matcher(u.getEmployeeNo().trim());
                    if (m.matches()) {
                        maxNum = Math.max(maxNum, Integer.parseInt(m.group(1)));
                    }
                }
            }
        }
        String candidate = String.format("KP-%04d", maxNum + 1);
        Long dup = sysUserMapper.selectCount(
                new LambdaQueryWrapper<SysUser>().eq(SysUser::getEmployeeNo, candidate));
        while (dup != null && dup > 0) {
            maxNum++;
            candidate = String.format("KP-%04d", maxNum + 1);
            dup = sysUserMapper.selectCount(
                    new LambdaQueryWrapper<SysUser>().eq(SysUser::getEmployeeNo, candidate));
        }
        return candidate;
    }

    private static String resolveDefaultJobTitle(String role, String department) {
        if ("ADMIN".equalsIgnoreCase(role)) {
            return "平台系统管理员";
        }
        if ("研发部".equals(department)) {
            return "研发工程师";
        }
        if (StringUtils.hasText(department) && department.endsWith("部") && department.length() > 1) {
            return department.substring(0, department.length() - 1) + "专员";
        }
        return "员工";
    }
}
