package com.knowpulse.controller;

import com.knowpulse.common.Result;
import com.knowpulse.dto.KbBaseRequest;
import com.knowpulse.dto.KbBaseVO;
import com.knowpulse.security.RequireAdmin;
import com.knowpulse.security.UserContext;
import com.knowpulse.service.KbBaseService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "知识库分类管理")
@RestController
@RequestMapping("/api/kb")
@RequiredArgsConstructor
public class KbBaseController {

    private final KbBaseService kbBaseService;

    @Operation(summary = "查询全部知识库（所有登录用户可见）")
    @GetMapping
    public Result<List<KbBaseVO>> listAll() {
        return Result.ok(kbBaseService.listAll());
    }

    @Operation(summary = "创建知识库")
    @RequireAdmin
    @PostMapping
    public Result<KbBaseVO> create(@Valid @RequestBody KbBaseRequest request) {
        return Result.ok(kbBaseService.create(request, UserContext.getUserId()));
    }

    @Operation(summary = "更新知识库")
    @RequireAdmin
    @PutMapping("/{id}")
    public Result<KbBaseVO> update(@PathVariable Long id, @Valid @RequestBody KbBaseRequest request) {
        return Result.ok(kbBaseService.update(id, request));
    }

    @Operation(summary = "删除知识库（级联清理文档、切片与向量）")
    @RequireAdmin
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        kbBaseService.delete(id);
        return Result.ok();
    }
}
