package com.knowpulse;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.knowpulse.dto.CreateUserRequest;
import com.knowpulse.dto.UpdateProfileRequest;
import com.knowpulse.dto.UserInfoVO;
import com.knowpulse.entity.ChatFeedback;
import com.knowpulse.entity.KbBase;
import com.knowpulse.entity.KbDocument;
import com.knowpulse.entity.SysUser;
import com.knowpulse.mapper.ApiUsageLogMapper;
import com.knowpulse.mapper.ChatFavoriteMapper;
import com.knowpulse.mapper.ChatFeedbackMapper;
import com.knowpulse.mapper.ChatMessageMapper;
import com.knowpulse.mapper.ChatSessionMapper;
import com.knowpulse.mapper.KbBaseMapper;
import com.knowpulse.mapper.KbDocChunkMapper;
import com.knowpulse.mapper.KbDocumentMapper;
import com.knowpulse.mapper.SysUserMapper;
import com.knowpulse.rag.governance.HotQaCacheService;
import com.knowpulse.rag.governance.RateLimitService;
import com.knowpulse.rag.ingest.DocumentIngestionService;
import com.knowpulse.rag.ingest.DocumentParser;
import com.knowpulse.rag.retrieve.HybridRetrievalService;
import com.knowpulse.security.KbPermissionService;
import com.knowpulse.security.TokenBlacklistService;
import com.knowpulse.service.AuditLogService;
import com.knowpulse.service.impl.AdminUserServiceImpl;
import com.knowpulse.service.impl.ChatServiceImpl;
import com.knowpulse.service.impl.KbDocumentServiceImpl;
import com.knowpulse.service.impl.UserProfileServiceImpl;
import com.knowpulse.storage.FileStorageService;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.Executor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EnterpriseWorkflowTest {

    @BeforeAll
    static void initMybatisLambdaCache() {
        MybatisConfiguration cfg = new MybatisConfiguration();
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(cfg, "");
        TableInfoHelper.initTableInfo(assistant, SysUser.class);
        TableInfoHelper.initTableInfo(assistant, KbDocument.class);
        TableInfoHelper.initTableInfo(assistant, ChatFeedback.class);
    }

    @Test
    void adminCreateUserAndResetPasswordShouldWork() {
        SysUserMapper sysUserMapper = Mockito.mock(SysUserMapper.class);
        TokenBlacklistService blacklistService = Mockito.mock(TokenBlacklistService.class);
        AuditLogService auditLogService = Mockito.mock(AuditLogService.class);
        AdminUserServiceImpl service = new AdminUserServiceImpl(sysUserMapper, blacklistService, auditLogService);

        when(sysUserMapper.selectCount(any())).thenReturn(0L);
        SysUser existingNo = new SysUser();
        existingNo.setEmployeeNo("KP-1033");
        when(sysUserMapper.selectList(any())).thenReturn(List.of(existingNo));
        doAnswer(inv -> {
            SysUser u = inv.getArgument(0);
            u.setId(50L);
            when(sysUserMapper.selectById(50L)).thenReturn(u);
            return 1;
        }).when(sysUserMapper).insert(any(SysUser.class));

        CreateUserRequest req = new CreateUserRequest();
        req.setUsername("dev_new");
        req.setPassword("Init123456");
        req.setNickname("周子墨");
        req.setDepartment("研发部");
        req.setJobTitle("后端开发工程师");
        req.setEmail("dev_new@knowpulse.local");
        req.setRole("USER");

        UserInfoVO created = service.createUser(req, 1L);
        assertEquals("KP-1034", created.getEmployeeNo());
        assertEquals("研发部", created.getDepartment());
        assertEquals("USER", created.getRole());
        verify(auditLogService).log(eq(1L), any(), eq("USER"), eq("CREATE_USER"),
                eq("USER"), eq("50"), any(), any(), eq(true));

        service.resetPassword(50L, "NewPass123", 1L);
        verify(blacklistService).revokeAllUserTokens(50L);
        verify(auditLogService).log(eq(1L), any(), eq("USER"), eq("RESET_USER_PASSWORD"),
                eq("USER"), eq("50"), any(), any(), eq(true));
    }

    @Test
    void regularUserCannotChangeJobTitleInProfile() {
        SysUserMapper sysUserMapper = Mockito.mock(SysUserMapper.class);
        AuditLogService auditLogService = Mockito.mock(AuditLogService.class);
        UserProfileServiceImpl service = new UserProfileServiceImpl(
                sysUserMapper,
                Mockito.mock(ChatSessionMapper.class),
                Mockito.mock(ChatMessageMapper.class),
                Mockito.mock(ChatFavoriteMapper.class),
                Mockito.mock(ChatFeedbackMapper.class),
                Mockito.mock(TokenBlacklistService.class),
                auditLogService
        );

        SysUser emp = new SysUser();
        emp.setId(2L);
        emp.setUsername("employee");
        emp.setNickname("张明");
        emp.setRole("USER");
        emp.setDepartment("行政部");
        emp.setJobTitle("行政专员");
        when(sysUserMapper.selectById(2L)).thenReturn(emp);

        UpdateProfileRequest req = new UpdateProfileRequest();
        req.setNickname("张明");
        req.setJobTitle("财务总监");
        req.setEmail("zhangming@knowpulse.local");
        service.updateProfile(2L, req);

        ArgumentCaptor<SysUser> captor = ArgumentCaptor.forClass(SysUser.class);
        verify(sysUserMapper).updateById(captor.capture());
        assertEquals(null, captor.getValue().getJobTitle());
    }

    @Test
    void uploadingSameFileNameShouldOverwriteExistingDocument() {
        KbBaseMapper kbBaseMapper = Mockito.mock(KbBaseMapper.class);
        KbDocumentMapper kbDocumentMapper = Mockito.mock(KbDocumentMapper.class);
        FileStorageService fileStorageService = Mockito.mock(FileStorageService.class);
        DocumentIngestionService ingestionService = Mockito.mock(DocumentIngestionService.class);
        HotQaCacheService hotQaCacheService = Mockito.mock(HotQaCacheService.class);
        AuditLogService auditLogService = Mockito.mock(AuditLogService.class);

        KbDocumentServiceImpl service = new KbDocumentServiceImpl(
                kbBaseMapper,
                kbDocumentMapper,
                Mockito.mock(KbDocChunkMapper.class),
                fileStorageService,
                ingestionService,
                Mockito.mock(DocumentParser.class),
                hotQaCacheService,
                Mockito.mock(KbPermissionService.class),
                auditLogService
        );

        KbBase kb = new KbBase();
        kb.setId(1L);
        when(kbBaseMapper.selectById(1L)).thenReturn(kb);
        when(fileStorageService.getBucket()).thenReturn("knowpulse-docs");

        KbDocument oldDoc = new KbDocument();
        oldDoc.setId(99L);
        oldDoc.setKbId(1L);
        oldDoc.setFileName("员工手册.md");
        oldDoc.setMinioObjectKey("kb/1/old_key.md");
        when(kbDocumentMapper.selectOne(any())).thenReturn(oldDoc);
        when(kbDocumentMapper.selectById(99L)).thenReturn(oldDoc);

        MockMultipartFile file = new MockMultipartFile(
                "file", "员工手册.md", "text/markdown", "# 新版制度".getBytes(StandardCharsets.UTF_8));
        service.uploadDocument(1L, file, 1L);

        verify(kbDocumentMapper, never()).insert(any(KbDocument.class));
        verify(kbDocumentMapper).updateById(any(KbDocument.class));
        verify(fileStorageService).delete("kb/1/old_key.md");
        verify(hotQaCacheService).evictByKbId(1L);
        verify(ingestionService).processDocumentAsync(99L);
        verify(auditLogService).log(eq(1L), any(), eq("DOC"), eq("OVERWRITE_DOC"),
                eq("KB_DOCUMENT"), eq("99"), any(), any(), eq(true));
    }

    @Test
    void resolveFeedbackShouldPersistHandleRemark() {
        ChatFeedbackMapper feedbackMapper = Mockito.mock(ChatFeedbackMapper.class);
        ChatServiceImpl chatService = new ChatServiceImpl(
                Mockito.mock(ChatSessionMapper.class),
                Mockito.mock(ChatMessageMapper.class),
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

        ChatFeedback fb = new ChatFeedback();
        fb.setId(88L);
        fb.setStatus(0);
        when(feedbackMapper.selectById(anyLong())).thenReturn(fb);

        chatService.resolveFeedback(88L, "已更新《员工手册》差旅标准");
        assertEquals(1, fb.getStatus());
        assertEquals("已更新《员工手册》差旅标准", fb.getHandleRemark());
        verify(feedbackMapper).updateById(fb);
    }
}
