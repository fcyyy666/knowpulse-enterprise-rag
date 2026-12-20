package com.knowpulse.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.knowpulse.common.BusinessException;
import com.knowpulse.common.ErrorCode;
import com.knowpulse.dto.ChangePasswordRequest;
import com.knowpulse.dto.ChatFeedbackVO;
import com.knowpulse.dto.UpdateProfileRequest;
import com.knowpulse.dto.UserInfoVO;
import com.knowpulse.dto.UserStatsVO;
import com.knowpulse.entity.ChatFavorite;
import com.knowpulse.entity.ChatFeedback;
import com.knowpulse.entity.ChatMessage;
import com.knowpulse.entity.ChatSession;
import com.knowpulse.entity.SysUser;
import com.knowpulse.mapper.ChatFavoriteMapper;
import com.knowpulse.mapper.ChatFeedbackMapper;
import com.knowpulse.mapper.ChatMessageMapper;
import com.knowpulse.mapper.ChatSessionMapper;
import com.knowpulse.mapper.SysUserMapper;
import com.knowpulse.security.PasswordUtil;
import com.knowpulse.security.TokenBlacklistService;
import com.knowpulse.service.AuditLogService;
import com.knowpulse.service.UserProfileService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Service
@RequiredArgsConstructor
public class UserProfileServiceImpl implements UserProfileService {

    private final SysUserMapper sysUserMapper;
    private final ChatSessionMapper chatSessionMapper;
    private final ChatMessageMapper chatMessageMapper;
    private final ChatFavoriteMapper chatFavoriteMapper;
    private final ChatFeedbackMapper chatFeedbackMapper;
    private final TokenBlacklistService tokenBlacklistService;
    private final AuditLogService auditLogService;

    @Override
    public UserStatsVO getStats(Long userId) {
        long sessionCount = safeCount(chatSessionMapper.selectCount(
                new LambdaQueryWrapper<ChatSession>().eq(ChatSession::getUserId, userId)));
        long questionCount = safeCount(chatMessageMapper.selectCount(
                new LambdaQueryWrapper<ChatMessage>()
                        .eq(ChatMessage::getUserId, userId)
                        .eq(ChatMessage::getRole, "USER")));
        long favoriteCount = safeCount(chatFavoriteMapper.selectCount(
                new LambdaQueryWrapper<ChatFavorite>().eq(ChatFavorite::getUserId, userId)));
        long feedbackCount = safeCount(chatFeedbackMapper.selectCount(
                new LambdaQueryWrapper<ChatFeedback>().eq(ChatFeedback::getUserId, userId)));
        long resolvedFeedbackCount = safeCount(chatFeedbackMapper.selectCount(
                new LambdaQueryWrapper<ChatFeedback>()
                        .eq(ChatFeedback::getUserId, userId)
                        .eq(ChatFeedback::getStatus, 1)));
        return new UserStatsVO(sessionCount, questionCount, favoriteCount, feedbackCount, resolvedFeedbackCount);
    }

    @Override
    public UserInfoVO updateProfile(Long userId, UpdateProfileRequest request) {
        SysUser user = sysUserMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(ErrorCode.USER_NOT_FOUND);
        }
        SysUser update = new SysUser();
        update.setId(userId);
        update.setNickname(request.getNickname().trim());
        // 企业组织规范：仅系统管理员可在个人中心调整自身职务，普通员工职务由管理员统一维护
        if ("ADMIN".equalsIgnoreCase(user.getRole()) && request.getJobTitle() != null) {
            update.setJobTitle(request.getJobTitle().trim());
        }
        update.setEmail(StringUtils.hasText(request.getEmail()) ? request.getEmail().trim() : "");
        sysUserMapper.updateById(update);

        auditLogService.log(
                userId,
                user.getUsername(),
                "USER",
                "UPDATE_PROFILE",
                "USER",
                String.valueOf(userId),
                "更新个人资料：" + update.getNickname(),
                null,
                true
        );
        return AuthServiceImpl.toVO(sysUserMapper.selectById(userId));
    }

    @Override
    public void changePassword(Long userId, ChangePasswordRequest request) {
        SysUser user = sysUserMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(ErrorCode.USER_NOT_FOUND);
        }
        if (!PasswordUtil.matches(request.getOldPassword(), user.getPasswordHash())) {
            throw new BusinessException(ErrorCode.OLD_PASSWORD_ERROR);
        }
        SysUser update = new SysUser();
        update.setId(userId);
        update.setPasswordHash(PasswordUtil.encode(request.getNewPassword()));
        sysUserMapper.updateById(update);

        tokenBlacklistService.revokeAllUserTokens(userId);
        auditLogService.log(
                userId,
                user.getUsername(),
                "USER",
                "CHANGE_PASSWORD",
                "USER",
                String.valueOf(userId),
                "主动修改登录密码并失效旧令牌",
                null,
                true
        );
    }

    @Override
    public IPage<ChatFeedbackVO> pageMyFeedback(Long userId, long pageNum, long pageSize) {
        Page<ChatFeedback> page = new Page<>(pageNum, pageSize);
        LambdaQueryWrapper<ChatFeedback> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(ChatFeedback::getUserId, userId)
                .orderByDesc(ChatFeedback::getCreatedAt)
                .orderByDesc(ChatFeedback::getId);

        IPage<ChatFeedback> result = chatFeedbackMapper.selectPage(page, wrapper);
        return result.convert(fb -> {
            ChatFeedbackVO vo = new ChatFeedbackVO();
            vo.setId(fb.getId());
            vo.setMessageId(fb.getMessageId());
            vo.setSessionId(fb.getSessionId());
            vo.setUserId(fb.getUserId());
            vo.setRating(fb.getRating());
            vo.setComment(fb.getComment());
            vo.setStatus(fb.getStatus());
            vo.setHandleRemark(fb.getHandleRemark());
            vo.setCreatedAt(fb.getCreatedAt());

            ChatMessage assistantMsg = chatMessageMapper.selectById(fb.getMessageId());
            if (assistantMsg != null) {
                vo.setAnswerExcerpt(truncate(assistantMsg.getContent(), 120));
                ChatMessage userMsg = chatMessageMapper.selectOne(
                        new LambdaQueryWrapper<ChatMessage>()
                                .eq(ChatMessage::getSessionId, assistantMsg.getSessionId())
                                .eq(ChatMessage::getRole, "USER")
                                .lt(ChatMessage::getId, assistantMsg.getId())
                                .orderByDesc(ChatMessage::getId)
                                .last("LIMIT 1"));
                vo.setQuestion(userMsg != null ? truncate(userMsg.getContent(), 80) : "-");
            } else {
                vo.setQuestion("-");
                vo.setAnswerExcerpt("-");
            }
            return vo;
        });
    }

    private long safeCount(Long val) {
        return val == null ? 0L : val;
    }

    private String truncate(String val, int maxLen) {
        if (!StringUtils.hasText(val)) {
            return "-";
        }
        String trimmed = val.trim();
        return trimmed.length() <= maxLen ? trimmed : trimmed.substring(0, maxLen) + "...";
    }
}
