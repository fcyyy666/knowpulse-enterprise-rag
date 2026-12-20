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
            wrapper.and(w -> w.like(SysUser::getUsername, kw)
                    .or()
                    .like(SysUser::getNickname, kw)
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
}
