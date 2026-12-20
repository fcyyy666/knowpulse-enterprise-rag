package com.knowpulse.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.knowpulse.common.Result;
import com.knowpulse.dto.CreateUserRequest;
import com.knowpulse.dto.ResetPasswordRequest;
import com.knowpulse.dto.UpdateUserDepartmentRequest;
import com.knowpulse.dto.UpdateUserJobTitleRequest;
import com.knowpulse.dto.UpdateUserRoleRequest;
import com.knowpulse.dto.UpdateUserStatusRequest;
import com.knowpulse.dto.UserInfoVO;
import com.knowpulse.security.RequireAdmin;
import com.knowpulse.security.UserContext;
import com.knowpulse.service.AdminUserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "管理员-用户管理")
@RequireAdmin
@RestController
@RequestMapping("/api/admin/users")
@RequiredArgsConstructor
public class AdminUserController {

    private final AdminUserService adminUserService;

    @Operation(summary = "分页查询用户列表")
    @GetMapping
    public Result<IPage<UserInfoVO>> listUsers(
            @RequestParam(defaultValue = "1") long pageNum,
            @RequestParam(defaultValue = "10") long pageSize,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String department) {
        return Result.ok(adminUserService.pageUsers(pageNum, pageSize, keyword, department));
    }

    @Operation(summary = "管理员新增企业员工账号")
    @PostMapping
    public Result<UserInfoVO> createUser(@Valid @RequestBody CreateUserRequest request) {
        return Result.ok(adminUserService.createUser(request, UserContext.getUserId()));
    }

    @Operation(summary = "管理员重置用户登录密码")
    @PutMapping("/{id}/reset-password")
    public Result<Void> resetPassword(
            @PathVariable Long id,
            @Valid @RequestBody ResetPasswordRequest request) {
        adminUserService.resetPassword(id, request.getNewPassword(), UserContext.getUserId());
        return Result.ok();
    }

    @Operation(summary = "启用或禁用用户账号")
    @PutMapping("/{id}/status")
    public Result<Void> updateStatus(
            @PathVariable Long id,
            @Valid @RequestBody UpdateUserStatusRequest request) {
        adminUserService.updateStatus(id, request.getStatus(), UserContext.getUserId());
        return Result.ok();
    }

    @Operation(summary = "调整员工所属部门")
    @PutMapping("/{id}/department")
    public Result<Void> updateDepartment(
            @PathVariable Long id,
            @Valid @RequestBody UpdateUserDepartmentRequest request) {
        adminUserService.updateDepartment(id, request.getDepartment(), UserContext.getUserId());
        return Result.ok();
    }

    @Operation(summary = "变更用户角色（管理员提权或降权）")
    @PutMapping("/{id}/role")
    public Result<Void> updateRole(
            @PathVariable Long id,
            @Valid @RequestBody UpdateUserRoleRequest request) {
        adminUserService.updateRole(id, request.getRole(), request.getDepartment(), UserContext.getUserId());
        return Result.ok();
    }

    @Operation(summary = "调整员工职务")
    @PutMapping("/{id}/job-title")
    public Result<Void> updateJobTitle(
            @PathVariable Long id,
            @Valid @RequestBody UpdateUserJobTitleRequest request) {
        adminUserService.updateJobTitle(id, request.getJobTitle(), UserContext.getUserId());
        return Result.ok();
    }
}
