package com.knowpulse.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.knowpulse.common.Result;
import com.knowpulse.dto.ChangePasswordRequest;
import com.knowpulse.dto.ChatFeedbackVO;
import com.knowpulse.dto.UpdateProfileRequest;
import com.knowpulse.dto.UserInfoVO;
import com.knowpulse.dto.UserStatsVO;
import com.knowpulse.security.UserContext;
import com.knowpulse.service.UserProfileService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "个人中心")
@RestController
@RequestMapping("/api/user")
@RequiredArgsConstructor
public class UserProfileController {

    private final UserProfileService userProfileService;

    @Operation(summary = "获取个人使用统计")
    @GetMapping("/stats")
    public Result<UserStatsVO> stats() {
        return Result.ok(userProfileService.getStats(UserContext.getUserId()));
    }

    @Operation(summary = "更新个人资料")
    @PutMapping("/profile")
    public Result<UserInfoVO> updateProfile(@Valid @RequestBody UpdateProfileRequest request) {
        return Result.ok(userProfileService.updateProfile(UserContext.getUserId(), request));
    }

    @Operation(summary = "修改登录密码")
    @PutMapping("/password")
    public Result<Void> changePassword(@Valid @RequestBody ChangePasswordRequest request) {
        userProfileService.changePassword(UserContext.getUserId(), request);
        return Result.ok();
    }

    @Operation(summary = "分页查询我的反馈处理进度")
    @GetMapping("/feedback")
    public Result<IPage<ChatFeedbackVO>> myFeedback(
            @RequestParam(defaultValue = "1") long pageNum,
            @RequestParam(defaultValue = "10") long pageSize) {
        return Result.ok(userProfileService.pageMyFeedback(UserContext.getUserId(), pageNum, pageSize));
    }
}
