package com.knowpulse.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.knowpulse.common.Result;
import com.knowpulse.entity.SysAuditLog;
import com.knowpulse.mapper.SysAuditLogMapper;
import com.knowpulse.security.RequireAdmin;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "管理员-操作审计")
@RequireAdmin
@RestController
@RequestMapping("/api/admin/audit")
@RequiredArgsConstructor
public class AdminAuditController {

    private final SysAuditLogMapper sysAuditLogMapper;

    @Operation(summary = "分页查询系统操作审计日志")
    @GetMapping
    public Result<IPage<SysAuditLog>> pageAuditLogs(
            @RequestParam(defaultValue = "1") long pageNum,
            @RequestParam(defaultValue = "15") long pageSize,
            @RequestParam(required = false) String module,
            @RequestParam(required = false) Integer success,
            @RequestParam(required = false) String keyword) {
        Page<SysAuditLog> page = new Page<>(pageNum, pageSize);
        LambdaQueryWrapper<SysAuditLog> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(module)) {
            wrapper.eq(SysAuditLog::getModule, module.trim().toUpperCase());
        }
        if (success != null) {
            wrapper.eq(SysAuditLog::getSuccess, success);
        }
        if (StringUtils.hasText(keyword)) {
            String kw = keyword.trim();
            wrapper.and(w -> w.like(SysAuditLog::getUsername, kw)
                    .or()
                    .like(SysAuditLog::getAction, kw)
                    .or()
                    .like(SysAuditLog::getDetail, kw)
                    .or()
                    .like(SysAuditLog::getIp, kw));
        }
        wrapper.orderByDesc(SysAuditLog::getCreatedAt).orderByDesc(SysAuditLog::getId);
        return Result.ok(sysAuditLogMapper.selectPage(page, wrapper));
    }
}
