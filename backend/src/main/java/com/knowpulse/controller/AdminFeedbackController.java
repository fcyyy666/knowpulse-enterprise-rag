package com.knowpulse.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.knowpulse.common.Result;
import com.knowpulse.dto.ChatFeedbackVO;
import com.knowpulse.security.RequireAdmin;
import com.knowpulse.service.ChatService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "管理员问答反馈管理")
@RestController
@RequestMapping("/api/admin/feedback")
@RequireAdmin
@RequiredArgsConstructor
public class AdminFeedbackController {

    private final ChatService chatService;

    @Operation(summary = "分页查询问答反馈列表")
    @GetMapping
    public Result<IPage<ChatFeedbackVO>> pageFeedback(
            @RequestParam(defaultValue = "1") long pageNum,
            @RequestParam(defaultValue = "10") long pageSize,
            @RequestParam(required = false) Integer rating,
            @RequestParam(required = false) Integer status) {
        return Result.ok(chatService.pageAdminFeedback(pageNum, pageSize, rating, status));
    }

    @Operation(summary = "标记反馈为已处理")
    @PutMapping("/{id}/resolve")
    public Result<Void> resolveFeedback(@PathVariable Long id) {
        chatService.resolveFeedback(id);
        return Result.ok();
    }
}
