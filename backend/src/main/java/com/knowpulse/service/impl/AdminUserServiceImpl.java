package com.knowpulse.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.knowpulse.common.BusinessException;
import com.knowpulse.common.DepartmentConstants;
import com.knowpulse.common.ErrorCode;
import com.knowpulse.dto.UserInfoVO;
import com.knowpulse.entity.SysUser;
import com.knowpulse.mapper.SysUserMapper;
import com.knowpulse.security.TokenBlacklistService;
import com.knowpulse.security.UserContext;
import com.knowpulse.service.AdminUserService;
import com.knowpulse.service.AuditLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.Locale;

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
