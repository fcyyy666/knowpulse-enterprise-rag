package com.knowpulse;

import com.knowpulse.common.BusinessException;
import com.knowpulse.common.ErrorCode;
import com.knowpulse.dto.ChangePasswordRequest;
import com.knowpulse.dto.ChatFavoriteVO;
import com.knowpulse.dto.UpdateProfileRequest;
import com.knowpulse.dto.UserInfoVO;
import com.knowpulse.entity.ChatFavorite;
import com.knowpulse.entity.ChatMessage;
import com.knowpulse.entity.SysUser;
import com.knowpulse.mapper.ChatFavoriteMapper;
import com.knowpulse.mapper.ChatFeedbackMapper;
import com.knowpulse.mapper.ChatMessageMapper;
import com.knowpulse.mapper.ChatSessionMapper;
import com.knowpulse.mapper.SysUserMapper;
import com.knowpulse.security.PasswordUtil;
import com.knowpulse.security.TokenBlacklistService;
import com.knowpulse.service.AuditLogService;
import com.knowpulse.service.impl.ChatFavoriteServiceImpl;
import com.knowpulse.service.impl.UserProfileServiceImpl;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class Batch3EmployeeFeaturesTest {

    @Test
    void favoriteIdempotentAndRejectsOtherUser() {
        ChatFavoriteMapper favMapper = Mockito.mock(ChatFavoriteMapper.class);
        ChatMessageMapper msgMapper = Mockito.mock(ChatMessageMapper.class);
        ChatFavoriteServiceImpl service = new ChatFavoriteServiceImpl(favMapper, msgMapper);

        ChatMessage assistantMsg = new ChatMessage();
        assistantMsg.setId(100L);
        assistantMsg.setSessionId(10L);
        assistantMsg.setUserId(2L);
        assistantMsg.setRole("ASSISTANT");
        assistantMsg.setContent("一线城市住宿上限 500 元/晚。");
        when(msgMapper.selectById(100L)).thenReturn(assistantMsg);

        // 非本人消息拒绝收藏
        BusinessException ex = assertThrows(BusinessException.class, () -> service.addFavorite(3L, 100L));
        assertEquals(ErrorCode.MESSAGE_NOT_FOUND.getCode(), ex.getCode());

        // 幂等返回已有收藏
        ChatFavorite existing = new ChatFavorite();
        existing.setId(1L);
        existing.setUserId(2L);
        existing.setSessionId(10L);
        existing.setMessageId(100L);
        existing.setQuestion("差旅住宿上限");
        existing.setAnswerPreview("一线城市住宿上限 500 元/晚。");
        existing.setCreatedAt(LocalDateTime.now());
        when(favMapper.selectOne(any())).thenReturn(existing);

        ChatFavoriteVO vo = service.addFavorite(2L, 100L);
        assertEquals(100L, vo.getMessageId());
        assertEquals("差旅住宿上限", vo.getQuestion());
    }

    @Test
    void profileUpdateAndChangePasswordRevokesTokens() {
        SysUserMapper userMapper = Mockito.mock(SysUserMapper.class);
        ChatSessionMapper sessMapper = Mockito.mock(ChatSessionMapper.class);
        ChatMessageMapper msgMapper = Mockito.mock(ChatMessageMapper.class);
        ChatFavoriteMapper favMapper = Mockito.mock(ChatFavoriteMapper.class);
        ChatFeedbackMapper fbMapper = Mockito.mock(ChatFeedbackMapper.class);
        TokenBlacklistService blacklist = Mockito.mock(TokenBlacklistService.class);
        AuditLogService audit = Mockito.mock(AuditLogService.class);

        UserProfileServiceImpl service = new UserProfileServiceImpl(
                userMapper, sessMapper, msgMapper, favMapper, fbMapper, blacklist, audit);

        SysUser user = new SysUser();
        user.setId(2L);
        user.setUsername("employee");
        user.setNickname("张明");
        user.setEmail("old@knowpulse.local");
        user.setRole("USER");
        user.setDepartment("行政部");
        user.setStatus(1);
        user.setPasswordHash(PasswordUtil.encode("123456"));
        when(userMapper.selectById(2L)).thenReturn(user);

        // 原密码错误抛 1008
        ChangePasswordRequest badPwd = new ChangePasswordRequest();
        badPwd.setOldPassword("wrong");
        badPwd.setNewPassword("abc12345");
        BusinessException ex = assertThrows(BusinessException.class, () -> service.changePassword(2L, badPwd));
        assertEquals(ErrorCode.OLD_PASSWORD_ERROR.getCode(), ex.getCode());

        // 正确修改密码触发全量吊销令牌
        ChangePasswordRequest okPwd = new ChangePasswordRequest();
        okPwd.setOldPassword("123456");
        okPwd.setNewPassword("abc12345");
        service.changePassword(2L, okPwd);
        verify(blacklist).revokeAllUserTokens(2L);

        // 更新个人资料
        UpdateProfileRequest prof = new UpdateProfileRequest();
        prof.setNickname("张明（更新）");
        prof.setEmail("new@knowpulse.local");
        UserInfoVO vo = service.updateProfile(2L, prof);
        assertTrue(vo.getDepartment().equals("行政部"));
        verify(userMapper, Mockito.atLeastOnce()).updateById(any(SysUser.class));
    }
}
