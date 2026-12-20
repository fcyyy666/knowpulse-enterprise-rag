package com.knowpulse.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.knowpulse.common.BusinessException;
import com.knowpulse.common.DepartmentConstants;
import com.knowpulse.common.ErrorCode;
import com.knowpulse.dto.CreateUserRequest;
import com.knowpulse.dto.UserInfoVO;
import com.knowpulse.entity.SysUser;
import com.knowpulse.mapper.SysUserMapper;
import com.knowpulse.security.PasswordUtil;
import com.knowpulse.security.TokenBlacklistService;
import com.knowpulse.security.UserContext;
import com.knowpulse.service.AdminUserService;
import com.knowpulse.service.AuditLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class AdminUserServiceImpl implements AdminUserService {

    private final SysUserMapper sysUserMapper;
    private final TokenBlacklistService tokenBlacklistService;
    private final AuditLogService auditLogService;

    @Override
    public IPage<UserInfoVO> pageUsers(long pageNum, long pageSize, String keyword, String department) {
        Page<SysUser> page = new Page<>(pageNum, pageSize);
        LambdaQueryWrapper<SysUser> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(department)) {
            wrapper.eq(SysUser::getDepartment, department.trim());
        }
        if (StringUtils.hasText(keyword)) {
            String kw = keyword.trim();
            wrapper.and(w -> w.like(SysUser::getEmployeeNo, kw)
                    .or()
                    .like(SysUser::getUsername, kw)
                    .or()
                    .like(SysUser::getNickname, kw)
                    .or()
                    .like(SysUser::getJobTitle, kw)
                    .or()
                    .like(SysUser::getEmail, kw)
                    .or()
                    .like(SysUser::getDepartment, kw));
        }
        wrapper.orderByDesc(SysUser::getCreatedAt).orderByDesc(SysUser::getId);
        IPage<SysUser> result = sysUserMapper.selectPage(page, wrapper);
        return result.convert(AuthServiceImpl::toVO);
    }

    @Override
    public UserInfoVO createUser(CreateUserRequest request, Long operatorId) {
        String username = request.getUsername().trim();
        Long count = sysUserMapper.selectCount(
                new LambdaQueryWrapper<SysUser>().eq(SysUser::getUsername, username));
        if (count != null && count > 0) {
            throw new BusinessException(ErrorCode.USERNAME_EXISTS);
        }

        String targetRole = StringUtils.hasText(request.getRole())
                ? request.getRole().trim().toUpperCase(Locale.ROOT)
                : "USER";
        if (!"ADMIN".equals(targetRole) && !"USER".equals(targetRole)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST.getCode(), "角色仅支持 ADMIN 或 USER");
        }

        String department = "ADMIN".equals(targetRole)
                ? DepartmentConstants.ADMIN_DEPARTMENT
                : DepartmentConstants.normalizeForEmployee(request.getDepartment());
        String jobTitle = StringUtils.hasText(request.getJobTitle())
                ? request.getJobTitle().trim()
                : ("ADMIN".equals(targetRole) ? "平台系统管理员" : resolveDefaultJobTitle(department));
        String employeeNo = generateNextEmployeeNo();

        SysUser user = new SysUser();
        user.setEmployeeNo(employeeNo);
        user.setUsername(username);
        user.setPasswordHash(PasswordUtil.encode(request.getPassword()));
        user.setNickname(request.getNickname().trim());
        user.setJobTitle(jobTitle);
        user.setEmail(StringUtils.hasText(request.getEmail()) ? request.getEmail().trim() : null);
        user.setRole(targetRole);
        user.setDepartment(department);
        user.setStatus(1);
        sysUserMapper.insert(user);

        SysUser saved = sysUserMapper.selectById(user.getId());
        UserContext.LoginUser operator = UserContext.get();
        auditLogService.log(
                operatorId,
                operator != null ? operator.getUsername() : "admin",
                "USER",
                "CREATE_USER",
                "USER",
                String.valueOf(saved != null ? saved.getId() : ""),
                String.format("后台新建账号：%s（%s / %s / %s）", username, employeeNo, department, targetRole),
                null,
                true
        );
        return AuthServiceImpl.toVO(saved != null ? saved : user);
    }

    @Override
    public void resetPassword(Long targetUserId, String newPassword, Long operatorId) {
        SysUser user = sysUserMapper.selectById(targetUserId);
        if (user == null) {
            throw new BusinessException(ErrorCode.USER_NOT_FOUND);
        }
        SysUser update = new SysUser();
        update.setId(targetUserId);
        update.setPasswordHash(PasswordUtil.encode(newPassword));
        sysUserMapper.updateById(update);

        tokenBlacklistService.revokeAllUserTokens(targetUserId);

        UserContext.LoginUser operator = UserContext.get();
        auditLogService.log(
                operatorId,
                operator != null ? operator.getUsername() : "admin",
                "USER",
                "RESET_USER_PASSWORD",
                "USER",
                String.valueOf(targetUserId),
                String.format("管理员重置用户 %s 登录密码并强制下线旧会话", user.getUsername()),
                null,
                true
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

    private static String resolveDefaultJobTitle(String department) {
        if ("研发部".equals(department)) {
            return "研发工程师";
        }
        if (StringUtils.hasText(department) && department.endsWith("部") && department.length() > 1) {
            return department.substring(0, department.length() - 1) + "专员";
        }
        return "员工";
    }

    @Override
    public void updateStatus(Long targetUserId, Integer status, Long operatorId) {
        if (targetUserId.equals(operatorId) && Integer.valueOf(0).equals(status)) {
            throw new BusinessException(ErrorCode.CANNOT_DISABLE_SELF);
        }
        SysUser user = sysUserMapper.selectById(targetUserId);
        if (user == null) {
            throw new BusinessException(ErrorCode.USER_NOT_FOUND);
        }
        SysUser update = new SysUser();
        update.setId(targetUserId);
        update.setStatus(status);
        sysUserMapper.updateById(update);

        if (Integer.valueOf(0).equals(status)) {
            tokenBlacklistService.revokeAllUserTokens(targetUserId);
        }

        UserContext.LoginUser operator = UserContext.get();
        auditLogService.log(
                operatorId,
                operator != null ? operator.getUsername() : "admin",
                "USER",
                "UPDATE_USER_STATUS",
                "USER",
                String.valueOf(targetUserId),
                String.format("%s账号：%s", Integer.valueOf(1).equals(status) ? "启用" : "禁用", user.getUsername()),
                null,
                true
        );
    }

    @Override
    public void updateDepartment(Long targetUserId, String department, Long operatorId) {
        SysUser user = sysUserMapper.selectById(targetUserId);
        if (user == null) {
            throw new BusinessException(ErrorCode.USER_NOT_FOUND);
        }
        if ("ADMIN".equalsIgnoreCase(user.getRole())) {
            throw new BusinessException(ErrorCode.BAD_REQUEST.getCode(), "系统管理员归属全局管理，无需调整业务部门");
        }
        String normalized = DepartmentConstants.normalizeForEmployee(department);
        SysUser update = new SysUser();
        update.setId(targetUserId);
        update.setDepartment(normalized);
        sysUserMapper.updateById(update);

        UserContext.LoginUser operator = UserContext.get();
        auditLogService.log(
                operatorId,
                operator != null ? operator.getUsername() : "admin",
                "USER",
                "UPDATE_USER_DEPARTMENT",
                "USER",
                String.valueOf(targetUserId),
                String.format("调整用户 %s 部门：%s -> %s", user.getUsername(), user.getDepartment(), normalized),
                null,
                true
        );
    }

    @Override
    public void updateRole(Long targetUserId, String role, String department, Long operatorId) {
        if (targetUserId.equals(operatorId)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST.getCode(), "不能修改当前登录管理员自身的角色");
        }
        SysUser user = sysUserMapper.selectById(targetUserId);
        if (user == null) {
            throw new BusinessException(ErrorCode.USER_NOT_FOUND);
        }
        String targetRole = role == null ? "" : role.trim().toUpperCase(Locale.ROOT);
        if (!"ADMIN".equals(targetRole) && !"USER".equals(targetRole)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST.getCode(), "角色仅支持 ADMIN 或 USER");
        }
        if (targetRole.equalsIgnoreCase(user.getRole())) {
            return;
        }
        if ("ADMIN".equalsIgnoreCase(user.getRole()) && "USER".equals(targetRole)) {
            Long activeAdmins = sysUserMapper.selectCount(new LambdaQueryWrapper<SysUser>()
                    .eq(SysUser::getRole, "ADMIN")
                    .eq(SysUser::getStatus, 1));
            if (activeAdmins == null || activeAdmins <= 1) {
                throw new BusinessException(ErrorCode.BAD_REQUEST.getCode(), "系统至少需要保留一名启用状态的系统管理员");
            }
        }

        String targetDept = "ADMIN".equals(targetRole)
                ? DepartmentConstants.ADMIN_DEPARTMENT
                : DepartmentConstants.normalizeForEmployee(department);
        SysUser update = new SysUser();
        update.setId(targetUserId);
        update.setRole(targetRole);
        update.setDepartment(targetDept);
        if ("ADMIN".equals(targetRole) && !StringUtils.hasText(user.getJobTitle())) {
            update.setJobTitle("平台系统管理员");
        }
        sysUserMapper.updateById(update);

        tokenBlacklistService.revokeAllUserTokens(targetUserId);

        UserContext.LoginUser operator = UserContext.get();
        auditLogService.log(
                operatorId,
                operator != null ? operator.getUsername() : "admin",
                "USER",
                "UPDATE_USER_ROLE",
                "USER",
                String.valueOf(targetUserId),
                String.format("变更用户 %s 角色：%s -> %s（部门：%s）",
                        user.getUsername(), user.getRole(), targetRole, targetDept),
                null,
                true
        );
    }

    @Override
    public void updateJobTitle(Long targetUserId, String jobTitle, Long operatorId) {
        SysUser user = sysUserMapper.selectById(targetUserId);
        if (user == null) {
            throw new BusinessException(ErrorCode.USER_NOT_FOUND);
        }
        String trimmed = jobTitle == null ? "" : jobTitle.trim();
        if (!StringUtils.hasText(trimmed)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST.getCode(), "职务不能为空");
        }
        SysUser update = new SysUser();
        update.setId(targetUserId);
        update.setJobTitle(trimmed);
        sysUserMapper.updateById(update);

        UserContext.LoginUser operator = UserContext.get();
        auditLogService.log(
                operatorId,
                operator != null ? operator.getUsername() : "admin",
                "USER",
                "UPDATE_USER_JOB_TITLE",
                "USER",
                String.valueOf(targetUserId),
                String.format("调整用户 %s 职务：%s -> %s", user.getUsername(), user.getJobTitle(), trimmed),
                null,
                true
        );
    }
}
