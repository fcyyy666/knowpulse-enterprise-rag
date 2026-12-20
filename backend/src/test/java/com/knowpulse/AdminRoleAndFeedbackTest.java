package com.knowpulse;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.knowpulse.common.BusinessException;
import com.knowpulse.config.SecurityProperties;
import com.knowpulse.dto.AuthResponse;
import com.knowpulse.dto.FeedbackRequest;
import com.knowpulse.dto.RegisterRequest;
import com.knowpulse.entity.ChatFeedback;
import com.knowpulse.entity.ChatMessage;
import com.knowpulse.entity.ChatSession;
import com.knowpulse.entity.SysUser;
import com.knowpulse.mapper.ApiUsageLogMapper;
import com.knowpulse.mapper.ChatFavoriteMapper;
import com.knowpulse.mapper.ChatFeedbackMapper;
import com.knowpulse.mapper.ChatMessageMapper;
import com.knowpulse.mapper.ChatSessionMapper;
import com.knowpulse.mapper.KbBaseMapper;
import com.knowpulse.mapper.SysUserMapper;
import com.knowpulse.rag.governance.HotQaCacheService;
import com.knowpulse.rag.governance.RateLimitService;
import com.knowpulse.rag.retrieve.HybridRetrievalService;
import com.knowpulse.security.CaptchaService;
import com.knowpulse.security.JwtUtil;
import com.knowpulse.security.KbPermissionService;
import com.knowpulse.security.LoginProtectionService;
import com.knowpulse.security.TokenBlacklistService;
import com.knowpulse.service.AuditLogService;
import com.knowpulse.service.impl.AdminUserServiceImpl;
import com.knowpulse.service.impl.AuthServiceImpl;
import com.knowpulse.service.impl.ChatServiceImpl;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminRoleAndFeedbackTest {

    @BeforeAll
    static void initMybatisLambdaCache() {
        MybatisConfiguration cfg = new MybatisConfiguration();
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(cfg, "");
        TableInfoHelper.initTableInfo(assistant, SysUser.class);
        TableInfoHelper.initTableInfo(assistant, ChatFeedback.class);
    }

    private AuthServiceImpl createAuthService(
            SysUserMapper sysUserMapper,
            AuditLogService auditLogService,
            SecurityProperties securityProperties) {
        JwtUtil jwtUtil = Mockito.mock(JwtUtil.class);
        CaptchaService captchaService = Mockito.mock(CaptchaService.class);
        LoginProtectionService loginProtectionService = Mockito.mock(LoginProtectionService.class);
        TokenBlacklistService tokenBlacklistService = Mockito.mock(TokenBlacklistService.class);
        when(captchaService.verifyAndConsume(any(), any())).thenReturn(true);
        when(jwtUtil.generateToken(any(), any(), any())).thenReturn("mock-jwt");
        return new AuthServiceImpl(
                sysUserMapper,
                jwtUtil,
                captchaService,
                loginProtectionService,
                tokenBlacklistService,
                auditLogService,
                securityProperties
        );
    }

    @Test
    void registerShouldSupportRegularUserAndInviteCodeAdmin() {
        SysUserMapper sysUserMapper = Mockito.mock(SysUserMapper.class);
        AuditLogService auditLogService = Mockito.mock(AuditLogService.class);
        SecurityProperties props = new SecurityProperties();
        props.setAdminInviteCode("KP-ADMIN-2026");

        AuthServiceImpl authService = createAuthService(sysUserMapper, auditLogService, props);

        when(sysUserMapper.selectCount(any())).thenReturn(0L);
        AtomicLong seq = new AtomicLong(10L);
        doAnswer(inv -> {
            SysUser u = inv.getArgument(0);
            u.setId(seq.incrementAndGet());
            when(sysUserMapper.selectById(u.getId())).thenReturn(u);
            return 1;
        }).when(sysUserMapper).insert(any(SysUser.class));

        // 1. 普通员工注册（验证自动生成工号与职务）
        RegisterRequest userReq = new RegisterRequest();
        userReq.setUsername("new_emp");
        userReq.setPassword("abc123456");
        userReq.setNickname("新员工");
        userReq.setDepartment("研发部");
        userReq.setJobTitle("后端开发工程师");
        AuthResponse userResp = authService.register(userReq, null);
        assertEquals("USER", userResp.getUser().getRole());
        assertEquals("研发部", userResp.getUser().getDepartment());
        assertEquals("KP-1001", userResp.getUser().getEmployeeNo());
        assertEquals("后端开发工程师", userResp.getUser().getJobTitle());

        // 2. 凭正确邀请码注册管理员（未填职务时默认平台系统管理员）
        RegisterRequest adminReq = new RegisterRequest();
        adminReq.setUsername("new_admin");
        adminReq.setPassword("abc123456");
        adminReq.setNickname("新管理员");
        adminReq.setDepartment("研发部");
        adminReq.setAdminInviteCode("KP-ADMIN-2026");
        AuthResponse adminResp = authService.register(adminReq, null);
        assertEquals("ADMIN", adminResp.getUser().getRole());
        assertEquals("系统管理", adminResp.getUser().getDepartment());
        assertEquals("平台系统管理员", adminResp.getUser().getJobTitle());

        // 3. 错误邀请码被拒绝并记失败审计日志
        RegisterRequest badReq = new RegisterRequest();
        badReq.setUsername("hacker");
        badReq.setPassword("abc123456");
        badReq.setNickname("测试");
        badReq.setAdminInviteCode("WRONG-CODE");
        assertThrows(BusinessException.class, () -> authService.register(badReq, null));
        verify(auditLogService).log(any(), eq("hacker"), eq("AUTH"), eq("REGISTER_ADMIN_FAIL"),
                eq("USER"), eq("hacker"), any(), any(), eq(false));
    }

    @Test
    void updateRoleEnforcesSelfAndLastAdminGuardsAndRevokesTokens() {
        SysUserMapper sysUserMapper = Mockito.mock(SysUserMapper.class);
        TokenBlacklistService blacklistService = Mockito.mock(TokenBlacklistService.class);
        AuditLogService auditLogService = Mockito.mock(AuditLogService.class);
        AdminUserServiceImpl service = new AdminUserServiceImpl(sysUserMapper, blacklistService, auditLogService);

        // 1. 不能修改自己角色
        assertThrows(BusinessException.class, () -> service.updateRole(1L, "USER", "行政部", 1L));

        // 2. 仅剩一名启用管理员时禁止降权
        SysUser onlyAdmin = new SysUser();
        onlyAdmin.setId(2L);
        onlyAdmin.setUsername("admin2");
        onlyAdmin.setRole("ADMIN");
        onlyAdmin.setStatus(1);
        when(sysUserMapper.selectById(2L)).thenReturn(onlyAdmin);
        when(sysUserMapper.selectCount(any())).thenReturn(1L);
        assertThrows(BusinessException.class, () -> service.updateRole(2L, "USER", "行政部", 1L));

        // 3. 提权普通员工为 ADMIN，自动切换至系统管理并吊销旧 Token
        SysUser emp = new SysUser();
        emp.setId(3L);
        emp.setUsername("dev_li");
        emp.setRole("USER");
        emp.setDepartment("研发部");
        emp.setStatus(1);
        when(sysUserMapper.selectById(3L)).thenReturn(emp);

        service.updateRole(3L, "ADMIN", null, 1L);

        ArgumentCaptor<SysUser> captor = ArgumentCaptor.forClass(SysUser.class);
        verify(sysUserMapper).updateById(captor.capture());
        assertEquals("ADMIN", captor.getValue().getRole());
        assertEquals("系统管理", captor.getValue().getDepartment());
        verify(blacklistService).revokeAllUserTokens(3L);

        // 4. 调整员工职务
        service.updateJobTitle(3L, "技术专家", 1L);
        verify(auditLogService).log(eq(1L), any(), eq("USER"), eq("UPDATE_USER_JOB_TITLE"),
                eq("USER"), eq("3"), any(), any(), eq(true));
    }

    @Test
    void positiveFeedbackAutoArchivesWhileNegativeFeedbackRemainsPending() {
        ChatSessionMapper sessionMapper = Mockito.mock(ChatSessionMapper.class);
        ChatMessageMapper messageMapper = Mockito.mock(ChatMessageMapper.class);
        ChatFeedbackMapper feedbackMapper = Mockito.mock(ChatFeedbackMapper.class);

        ChatServiceImpl chatService = new ChatServiceImpl(
                sessionMapper,
                messageMapper,
                feedbackMapper,
                Mockito.mock(ApiUsageLogMapper.class),
                Mockito.mock(KbBaseMapper.class),
                Mockito.mock(SysUserMapper.class),
                Mockito.mock(HybridRetrievalService.class),
                Mockito.mock(RateLimitService.class),
                Mockito.mock(HotQaCacheService.class),
                Mockito.mock(OpenAiChatModel.class),
                Mockito.mock(StringRedisTemplate.class),
                new ObjectMapper(),
                Mockito.mock(Executor.class),
                Mockito.mock(KbPermissionService.class),
                Mockito.mock(ChatFavoriteMapper.class)
        );

        ChatSession session = new ChatSession();
        session.setId(100L);
        session.setUserId(5L);
        when(sessionMapper.selectById(100L)).thenReturn(session);

        ChatMessage msg = new ChatMessage();
        msg.setId(200L);
        msg.setSessionId(100L);
        msg.setRole("ASSISTANT");
        when(messageMapper.selectById(200L)).thenReturn(msg);
        when(feedbackMapper.selectOne(any())).thenReturn(null);

        FeedbackRequest likeReq = new FeedbackRequest();
        likeReq.setRating(1);
        chatService.submitFeedback(5L, 200L, likeReq);

        FeedbackRequest dislikeReq = new FeedbackRequest();
        dislikeReq.setRating(-1);
        dislikeReq.setComment("引用段落不完整");
        chatService.submitFeedback(5L, 200L, dislikeReq);

        ArgumentCaptor<ChatFeedback> captor = ArgumentCaptor.forClass(ChatFeedback.class);
        verify(feedbackMapper, Mockito.times(2)).insert(captor.capture());
        assertEquals(1, captor.getAllValues().get(0).getStatus());
        assertEquals(0, captor.getAllValues().get(1).getStatus());
    }
}
