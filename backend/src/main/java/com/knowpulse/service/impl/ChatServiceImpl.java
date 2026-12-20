package com.knowpulse.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.knowpulse.common.BusinessException;
import com.knowpulse.common.ErrorCode;
import com.knowpulse.dto.ChatFeedbackVO;
import com.knowpulse.dto.ChatMessageVO;
import com.knowpulse.dto.ChatSessionVO;
import com.knowpulse.dto.ChatStreamRequest;
import com.knowpulse.dto.CitationVO;
import com.knowpulse.dto.CreateSessionRequest;
import com.knowpulse.dto.FeedbackRequest;
import com.knowpulse.dto.UpdateSessionRequest;
import com.knowpulse.entity.ApiUsageLog;
import com.knowpulse.entity.ChatFavorite;
import com.knowpulse.entity.ChatFeedback;
import com.knowpulse.entity.ChatMessage;
import com.knowpulse.entity.ChatSession;
import com.knowpulse.entity.KbBase;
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
import com.knowpulse.rag.retrieve.RagPromptBuilder;
import com.knowpulse.rag.retrieve.RetrievedChunk;
import com.knowpulse.security.KbPermissionService;
import com.knowpulse.security.UserContext;
import com.knowpulse.service.ChatService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import reactor.core.Disposable;
import reactor.util.retry.Retry;

import java.io.IOException;
import java.util.concurrent.TimeoutException;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;

@Slf4j
@Service
public class ChatServiceImpl implements ChatService {

    private static final String DEFAULT_SESSION_TITLE = "新对话";
    private static final String REDIS_CTX_PREFIX = "kp:chat:ctx:";
    private static final Duration REDIS_CTX_TTL = Duration.ofHours(2);
    private static final long SSE_TIMEOUT_MS = 180_000L;

    private final ChatSessionMapper chatSessionMapper;
    private final ChatMessageMapper chatMessageMapper;
    private final ChatFeedbackMapper chatFeedbackMapper;
    private final ApiUsageLogMapper apiUsageLogMapper;
    private final KbBaseMapper kbBaseMapper;
    private final SysUserMapper sysUserMapper;
    private final HybridRetrievalService hybridRetrievalService;
    private final RateLimitService rateLimitService;
    private final HotQaCacheService hotQaCacheService;
    private final OpenAiChatModel openAiChatModel;
    private final StringRedisTemplate stringRedisTemplate;
    private final ObjectMapper objectMapper;
    private final Executor chatStreamExecutor;
    private final KbPermissionService kbPermissionService;
    private final ChatFavoriteMapper chatFavoriteMapper;

    @Value("${spring.ai.openai.api-key:}")
    private String configuredApiKey;

    @Value("${spring.ai.openai.chat.options.model:deepseek-chat}")
    private String modelName;

    @Value("${knowpulse.rag.history-max-messages:6}")
    private int historyMaxMessages;

    public ChatServiceImpl(
            ChatSessionMapper chatSessionMapper,
            ChatMessageMapper chatMessageMapper,
            ChatFeedbackMapper chatFeedbackMapper,
            ApiUsageLogMapper apiUsageLogMapper,
            KbBaseMapper kbBaseMapper,
            SysUserMapper sysUserMapper,
            HybridRetrievalService hybridRetrievalService,
            RateLimitService rateLimitService,
            HotQaCacheService hotQaCacheService,
            OpenAiChatModel openAiChatModel,
            StringRedisTemplate stringRedisTemplate,
            ObjectMapper objectMapper,
            @Qualifier("chatStreamExecutor") Executor chatStreamExecutor,
            KbPermissionService kbPermissionService,
            ChatFavoriteMapper chatFavoriteMapper) {
        this.chatSessionMapper = chatSessionMapper;
        this.chatMessageMapper = chatMessageMapper;
        this.chatFeedbackMapper = chatFeedbackMapper;
        this.apiUsageLogMapper = apiUsageLogMapper;
        this.kbBaseMapper = kbBaseMapper;
        this.sysUserMapper = sysUserMapper;
        this.hybridRetrievalService = hybridRetrievalService;
        this.rateLimitService = rateLimitService;
        this.hotQaCacheService = hotQaCacheService;
        this.openAiChatModel = openAiChatModel;
        this.stringRedisTemplate = stringRedisTemplate;
        this.objectMapper = objectMapper;
        this.chatStreamExecutor = chatStreamExecutor;
        this.kbPermissionService = kbPermissionService;
        this.chatFavoriteMapper = chatFavoriteMapper;
    }

    @Override
    public List<ChatSessionVO> listSessions(Long userId) {
        List<ChatSession> sessions = chatSessionMapper.selectList(
                new LambdaQueryWrapper<ChatSession>()
                        .eq(ChatSession::getUserId, userId)
                        .orderByDesc(ChatSession::getUpdatedAt)
                        .orderByDesc(ChatSession::getId));
        Map<Long, String> kbNames = loadKbNames();
        return sessions.stream().map(s -> toSessionVO(s, kbNames)).toList();
    }

    @Override
    public ChatSessionVO createSession(Long userId, CreateSessionRequest req) {
        Long kbId = req == null ? null : req.getKbId();
        if (kbId != null) {
            ensureKbExistsAndAccessible(kbId);
        }
        String title = (req != null && StringUtils.hasText(req.getTitle()))
                ? req.getTitle().trim()
                : DEFAULT_SESSION_TITLE;

        ChatSession session = new ChatSession();
        session.setUserId(userId);
        session.setKbId(kbId);
        session.setTitle(title);
        session.setCreatedAt(LocalDateTime.now());
        session.setUpdatedAt(LocalDateTime.now());
        chatSessionMapper.insert(session);

        return toSessionVO(session, loadKbNames());
    }

    @Override
    public ChatSessionVO updateSession(Long userId, Long sessionId, UpdateSessionRequest req) {
        ChatSession session = getOwnedSession(userId, sessionId);
        if (req != null) {
            if (StringUtils.hasText(req.getTitle())) {
                session.setTitle(req.getTitle().trim());
            }
            if (Boolean.TRUE.equals(req.getUpdateKb())) {
                if (req.getKbId() != null) {
                    ensureKbExistsAndAccessible(req.getKbId());
                }
                session.setKbId(req.getKbId());
            } else if (req.getKbId() != null) {
                ensureKbExistsAndAccessible(req.getKbId());
                session.setKbId(req.getKbId());
            }
        }
        session.setUpdatedAt(LocalDateTime.now());
        chatSessionMapper.updateById(session);
        return toSessionVO(session, loadKbNames());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteSession(Long userId, Long sessionId) {
        getOwnedSession(userId, sessionId);
        chatFavoriteMapper.delete(new LambdaQueryWrapper<ChatFavorite>()
                .eq(ChatFavorite::getSessionId, sessionId));
        chatFeedbackMapper.delete(new LambdaQueryWrapper<ChatFeedback>()
                .eq(ChatFeedback::getSessionId, sessionId));
        chatMessageMapper.delete(new LambdaQueryWrapper<ChatMessage>()
                .eq(ChatMessage::getSessionId, sessionId));
        chatSessionMapper.deleteById(sessionId);
        try {
            stringRedisTemplate.delete(REDIS_CTX_PREFIX + sessionId);
        } catch (Exception ex) {
            log.warn("Failed to delete redis chat ctx key for sessionId={}: {}", sessionId, ex.getMessage());
        }
    }

    @Override
    public List<ChatMessageVO> listMessages(Long userId, Long sessionId) {
        getOwnedSession(userId, sessionId);
        List<ChatMessage> messages = chatMessageMapper.selectList(
                new LambdaQueryWrapper<ChatMessage>()
                        .eq(ChatMessage::getSessionId, sessionId)
                        .orderByAsc(ChatMessage::getCreatedAt)
                        .orderByAsc(ChatMessage::getId));
        if (messages.isEmpty()) {
            return List.of();
        }

        List<Long> msgIds = messages.stream().map(ChatMessage::getId).toList();
        Map<Long, ChatFeedback> feedbackMap = new HashMap<>();
        List<ChatFeedback> feedbacks = chatFeedbackMapper.selectList(
                new LambdaQueryWrapper<ChatFeedback>()
                        .eq(ChatFeedback::getUserId, userId)
                        .in(ChatFeedback::getMessageId, msgIds));
        for (ChatFeedback fb : feedbacks) {
            feedbackMap.put(fb.getMessageId(), fb);
        }

        Set<Long> favoritedIds = chatFavoriteMapper.selectList(
                        new LambdaQueryWrapper<ChatFavorite>()
                                .eq(ChatFavorite::getUserId, userId)
                                .in(ChatFavorite::getMessageId, msgIds))
                .stream()
                .map(ChatFavorite::getMessageId)
                .collect(Collectors.toSet());

        List<ChatMessageVO> vos = new ArrayList<>(messages.size());
        for (ChatMessage msg : messages) {
            ChatMessageVO vo = new ChatMessageVO();
            vo.setId(msg.getId());
            vo.setSessionId(msg.getSessionId());
            vo.setRole(msg.getRole());
            vo.setContent(msg.getContent());
            vo.setCitations(parseCitations(msg.getCitationsJson()));
            vo.setPromptTokens(msg.getPromptTokens());
            vo.setCompletionTokens(msg.getCompletionTokens());
            vo.setLatencyMs(msg.getLatencyMs());
            vo.setCacheHit(msg.getCacheHit());
            vo.setFavorited(favoritedIds.contains(msg.getId()));
            vo.setCreatedAt(msg.getCreatedAt());
            ChatFeedback fb = feedbackMap.get(msg.getId());
            if (fb != null) {
                vo.setFeedbackRating(fb.getRating());
                vo.setFeedbackComment(fb.getComment());
            }
            vos.add(vo);
        }
        return vos;
    }

    @Override
    public SseEmitter streamChat(Long userId, ChatStreamRequest req) {
        // 滑动窗口限流（在创建/写入会话与消息前触发，确保返回标准 HTTP 429 JSON）
        rateLimitService.checkChatRateLimit(userId);

        UserContext.LoginUser currentUser = UserContext.get();
        String question = req.getQuestion().trim();
        Long requestedKbId = req.getKbId();
        if (requestedKbId != null) {
            ensureKbExistsAndAccessible(requestedKbId);
        }

        // 在主线程完成会话归属校验或新建（不依赖异步线程中的 ThreadLocal）
        ChatSession session;
        boolean newlyCreated = false;
        if (req.getSessionId() != null) {
            session = getOwnedSession(userId, req.getSessionId());
            if (requestedKbId != null && !requestedKbId.equals(session.getKbId())) {
                session.setKbId(requestedKbId);
            }
        } else {
            session = new ChatSession();
            session.setUserId(userId);
            session.setKbId(requestedKbId);
            session.setTitle(buildAutoTitle(question));
            session.setCreatedAt(LocalDateTime.now());
            session.setUpdatedAt(LocalDateTime.now());
            chatSessionMapper.insert(session);
            newlyCreated = true;
        }

        if (!newlyCreated && DEFAULT_SESSION_TITLE.equals(session.getTitle())) {
            session.setTitle(buildAutoTitle(question));
        }
        session.setUpdatedAt(LocalDateTime.now());
        chatSessionMapper.updateById(session);

        final Long sessionId = session.getId();
        final String sessionTitle = session.getTitle();
        final Long effectiveKbId = requestedKbId != null ? requestedKbId : session.getKbId();
        if (effectiveKbId != null) {
            ensureKbExistsAndAccessible(effectiveKbId);
        }
        final List<Long> allowedKbIds = currentUser != null
                ? kbPermissionService.getAccessibleKbIds(currentUser)
                : null;
        final String permScope = kbPermissionService.buildCachePermissionScope(currentUser);

        // 在查询本轮 USER 消息之前加载历史上下文
        List<ChatMessage> history = loadRecentHistory(sessionId);

        // 保存本轮用户消息
        ChatMessage userMsg = new ChatMessage();
        userMsg.setSessionId(sessionId);
        userMsg.setUserId(userId);
        userMsg.setRole("USER");
        userMsg.setContent(question);
        userMsg.setPromptTokens(0);
        userMsg.setCompletionTokens(0);
        userMsg.setLatencyMs(0);
        userMsg.setCacheHit(0);
        userMsg.setCreatedAt(LocalDateTime.now());
        chatMessageMapper.insert(userMsg);

        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MS);
        AtomicBoolean cancelled = new AtomicBoolean(false);
        AtomicReference<Disposable> subscriptionRef = new AtomicReference<>();

        Runnable cancelTask = () -> {
            cancelled.set(true);
            Disposable d = subscriptionRef.getAndSet(null);
            if (d != null && !d.isDisposed()) {
                d.dispose();
            }
        };
        emitter.onCompletion(cancelTask);
        emitter.onTimeout(() -> {
            cancelTask.run();
            emitter.complete();
        });
        emitter.onError(ex -> cancelTask.run());

        chatStreamExecutor.execute(() -> executeRagStream(
                emitter, cancelled, subscriptionRef,
                userId, sessionId, sessionTitle, effectiveKbId,
                allowedKbIds, permScope, question, history
        ));

        return emitter;
    }

    private void executeRagStream(SseEmitter emitter,
                                  AtomicBoolean cancelled,
                                  AtomicReference<Disposable> subscriptionRef,
                                  Long userId,
                                  Long sessionId,
                                  String sessionTitle,
                                  Long effectiveKbId,
                                  List<Long> allowedKbIds,
                                  String permScope,
                                  String question,
                                  List<ChatMessage> history) {
        long startMs = System.currentTimeMillis();
        StringBuilder answerBuilder = new StringBuilder();
        AtomicInteger promptTokensRef = new AtomicInteger(0);
        AtomicInteger completionTokensRef = new AtomicInteger(0);

        try {
            // 1. 推送会话元信息
            Map<String, Object> sessionPayload = new HashMap<>();
            sessionPayload.put("sessionId", sessionId);
            sessionPayload.put("title", sessionTitle);
            sessionPayload.put("kbId", effectiveKbId);
            sendEvent(emitter, cancelled, "session", sessionPayload);

            // 1.5 热点问答 Redis 缓存（仅首轮无历史上下文的独立提问命中，按部门/权限域隔离）
            if (history.isEmpty()) {
                Optional<HotQaCacheService.CachedQaEntry> cachedOpt =
                        hotQaCacheService.get(effectiveKbId, permScope, question);
                if (cachedOpt.isPresent()) {
                    serveFromHotCache(
                            emitter, cancelled, userId, sessionId, question, history,
                            cachedOpt.get(), startMs
                    );
                    return;
                }
            }

            // 2. 混合检索 + 推送引用来源
            List<RetrievedChunk> chunks = hybridRetrievalService.retrieve(question, effectiveKbId, allowedKbIds);
            List<CitationVO> citations = toCitationVOs(chunks);
            sendEvent(emitter, cancelled, "citations", citations);

            if (cancelled.get()) {
                return;
            }

            // 3. 校验 DeepSeek API Key
            if (!isApiKeyConfigured()) {
                String errMsg = ErrorCode.LLM_API_KEY_MISSING.getMessage();
                saveUsageLog(userId, sessionId, 0, 0, elapsedMs(startMs), 0, 0, errMsg);
                sendEvent(emitter, cancelled, "error", Map.of("message", errMsg));
                completeQuietly(emitter);
                return;
            }

            // 4. 构建防幻觉多轮 Prompt
            Prompt prompt = RagPromptBuilder.buildPrompt(chunks, history, question, historyMaxMessages);
            int estimatedPromptTokens = estimatePromptTokens(chunks, history, question);

            // 5. 流式调用 DeepSeek API
            AtomicBoolean finished = new AtomicBoolean(false);
            String citationsJson = toJsonQuietly(citations);

            Disposable disposable = openAiChatModel.stream(prompt)
                    .retryWhen(Retry.backoff(2, Duration.ofMillis(400))
                            .filter(ex -> answerBuilder.isEmpty() && isTransientNetworkError(ex))
                            .doBeforeRetry(sig -> log.warn(
                                    "DeepSeek stream transient network error, retrying #{}: {}",
                                    sig.totalRetries() + 1, sig.failure().getMessage())))
                    .subscribe(
                    chatResponse -> {
                        if (cancelled.get()) {
                            return;
                        }
                        extractUsage(chatResponse, promptTokensRef, completionTokensRef);
                        String deltaText = extractDeltaText(chatResponse);
                        if (StringUtils.hasLength(deltaText)) {
                            answerBuilder.append(deltaText);
                            sendEvent(emitter, cancelled, "delta", Map.of("content", deltaText));
                        }
                    },
                    ex -> {
                        if (!finished.compareAndSet(false, true)) {
                            return;
                        }
                        int latency = elapsedMs(startMs);
                        String msg = formatLlmError(ex);
                        log.error("DeepSeek stream failed sessionId={}: {}", sessionId, ex.getMessage(), ex);
                        saveUsageLog(userId, sessionId, promptTokensRef.get(), completionTokensRef.get(),
                                latency, 0, 0, msg);
                        if (!cancelled.get()) {
                            sendEvent(emitter, cancelled, "error", Map.of("message", msg));
                            completeQuietly(emitter);
                        }
                    },
                    () -> {
                        if (!finished.compareAndSet(false, true)) {
                            return;
                        }
                        int latency = elapsedMs(startMs);
                        String finalAnswer = answerBuilder.toString();
                        int pTokens = promptTokensRef.get() > 0 ? promptTokensRef.get() : estimatedPromptTokens;
                        int cTokens = completionTokensRef.get() > 0
                                ? completionTokensRef.get()
                                : estimateTokens(finalAnswer);

                        ChatMessage assistantMsg = new ChatMessage();
                        assistantMsg.setSessionId(sessionId);
                        assistantMsg.setUserId(userId);
                        assistantMsg.setRole("ASSISTANT");
                        assistantMsg.setContent(finalAnswer);
                        assistantMsg.setCitationsJson(citationsJson);
                        assistantMsg.setPromptTokens(pTokens);
                        assistantMsg.setCompletionTokens(cTokens);
                        assistantMsg.setLatencyMs(latency);
                        assistantMsg.setCacheHit(0);
                        assistantMsg.setCreatedAt(LocalDateTime.now());
                        chatMessageMapper.insert(assistantMsg);

                        ChatSession touch = new ChatSession();
                        touch.setId(sessionId);
                        touch.setUpdatedAt(LocalDateTime.now());
                        chatSessionMapper.updateById(touch);

                        saveUsageLog(userId, sessionId, pTokens, cTokens, latency, 0, 1, null);
                        cacheRecentContext(sessionId, history, question, finalAnswer);
                        if (history.isEmpty() && !citations.isEmpty() && StringUtils.hasText(finalAnswer)) {
                            hotQaCacheService.put(effectiveKbId, permScope, question, finalAnswer, citations);
                        }

                        if (!cancelled.get()) {
                            Map<String, Object> donePayload = new HashMap<>();
                            donePayload.put("messageId", assistantMsg.getId());
                            donePayload.put("sessionId", sessionId);
                            donePayload.put("promptTokens", pTokens);
                            donePayload.put("completionTokens", cTokens);
                            donePayload.put("latencyMs", latency);
                            donePayload.put("cacheHit", false);
                            sendEvent(emitter, cancelled, "done", donePayload);
                            completeQuietly(emitter);
                        }
                    }
            );
            subscriptionRef.set(disposable);
            if (cancelled.get() && !disposable.isDisposed()) {
                disposable.dispose();
            }
        } catch (Exception ex) {
            int latency = elapsedMs(startMs);
            String msg = formatLlmError(ex);
            log.error("RAG stream orchestration error sessionId={}", sessionId, ex);
            saveUsageLog(userId, sessionId, promptTokensRef.get(), completionTokensRef.get(), latency, 0, 0, msg);
            if (!cancelled.get()) {
                sendEvent(emitter, cancelled, "error", Map.of("message", msg));
                completeQuietly(emitter);
            }
        }
    }

    @Override
    public void submitFeedback(Long userId, Long messageId, FeedbackRequest req) {
        if (req.getRating() == null || (req.getRating() != 1 && req.getRating() != -1)) {
            throw new BusinessException(ErrorCode.INVALID_RATING);
        }
        ChatMessage msg = chatMessageMapper.selectById(messageId);
        if (msg == null || !"ASSISTANT".equalsIgnoreCase(msg.getRole())) {
            throw new BusinessException(ErrorCode.MESSAGE_NOT_FOUND);
        }
        // 校验所属会话归属当前用户
        getOwnedSession(userId, msg.getSessionId());

        ChatFeedback existing = chatFeedbackMapper.selectOne(
                new LambdaQueryWrapper<ChatFeedback>()
                        .eq(ChatFeedback::getMessageId, messageId)
                        .eq(ChatFeedback::getUserId, userId));
        int initialStatus = Integer.valueOf(1).equals(req.getRating()) ? 1 : 0;
        if (existing == null) {
            ChatFeedback fb = new ChatFeedback();
            fb.setMessageId(messageId);
            fb.setSessionId(msg.getSessionId());
            fb.setUserId(userId);
            fb.setRating(req.getRating());
            fb.setComment(req.getComment() == null ? null : req.getComment().trim());
            fb.setStatus(initialStatus);
            fb.setCreatedAt(LocalDateTime.now());
            fb.setUpdatedAt(LocalDateTime.now());
            chatFeedbackMapper.insert(fb);
        } else {
            existing.setRating(req.getRating());
            existing.setComment(req.getComment() == null ? null : req.getComment().trim());
            existing.setStatus(initialStatus);
            existing.setUpdatedAt(LocalDateTime.now());
            chatFeedbackMapper.updateById(existing);
        }
    }

    @Override
    public IPage<ChatFeedbackVO> pageAdminFeedback(long pageNum, long pageSize, Integer rating, Integer status) {
        Page<ChatFeedback> page = new Page<>(pageNum, pageSize);
        LambdaQueryWrapper<ChatFeedback> qw = new LambdaQueryWrapper<ChatFeedback>()
                .eq(rating != null, ChatFeedback::getRating, rating)
                .eq(status != null, ChatFeedback::getStatus, status)
                .eq(Integer.valueOf(0).equals(status) && rating == null, ChatFeedback::getRating, -1)
                .orderByDesc(ChatFeedback::getCreatedAt)
                .orderByDesc(ChatFeedback::getId);
        IPage<ChatFeedback> result = chatFeedbackMapper.selectPage(page, qw);

        List<ChatFeedback> records = result.getRecords();
        if (records.isEmpty()) {
            return new Page<ChatFeedbackVO>(pageNum, pageSize, result.getTotal()).setRecords(List.of());
        }

        Set<Long> userIds = records.stream().map(ChatFeedback::getUserId).collect(Collectors.toSet());
        Map<Long, String> userNames = new HashMap<>();
        for (SysUser u : sysUserMapper.selectBatchIds(userIds)) {
            userNames.put(u.getId(), u.getNickname() != null ? u.getNickname() : u.getUsername());
        }

        Set<Long> msgIds = records.stream().map(ChatFeedback::getMessageId).collect(Collectors.toSet());
        Map<Long, ChatMessage> answerMap = new HashMap<>();
        for (ChatMessage m : chatMessageMapper.selectBatchIds(msgIds)) {
            answerMap.put(m.getId(), m);
        }

        List<ChatFeedbackVO> voList = new ArrayList<>(records.size());
        for (ChatFeedback fb : records) {
            ChatFeedbackVO vo = new ChatFeedbackVO();
            vo.setId(fb.getId());
            vo.setMessageId(fb.getMessageId());
            vo.setSessionId(fb.getSessionId());
            vo.setUserId(fb.getUserId());
            vo.setUsername(userNames.getOrDefault(fb.getUserId(), "未知用户"));
            vo.setRating(fb.getRating());
            vo.setComment(fb.getComment());
            vo.setStatus(fb.getStatus());
            vo.setHandleRemark(fb.getHandleRemark());
            vo.setCreatedAt(fb.getCreatedAt());

            ChatMessage ans = answerMap.get(fb.getMessageId());
            if (ans != null) {
                vo.setAnswerExcerpt(truncate(ans.getContent(), 160));
                ChatMessage prevUser = chatMessageMapper.selectOne(
                        new LambdaQueryWrapper<ChatMessage>()
                                .eq(ChatMessage::getSessionId, ans.getSessionId())
                                .eq(ChatMessage::getRole, "USER")
                                .lt(ChatMessage::getId, ans.getId())
                                .orderByDesc(ChatMessage::getId)
                                .last("LIMIT 1"));
                vo.setQuestion(prevUser != null ? prevUser.getContent() : "");
            }
            voList.add(vo);
        }

        Page<ChatFeedbackVO> voPage = new Page<>(result.getCurrent(), result.getSize(), result.getTotal());
        voPage.setRecords(voList);
        return voPage;
    }

    @Override
    public void resolveFeedback(Long id, String handleRemark) {
        ChatFeedback fb = chatFeedbackMapper.selectById(id);
        if (fb == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND.getCode(), "反馈记录不存在");
        }
        fb.setStatus(1);
        if (handleRemark != null) {
            String trimmed = handleRemark.trim();
            fb.setHandleRemark(trimmed.isEmpty() ? null : trimmed);
        }
        fb.setUpdatedAt(LocalDateTime.now());
        chatFeedbackMapper.updateById(fb);
    }

    private void serveFromHotCache(SseEmitter emitter,
                                   AtomicBoolean cancelled,
                                   Long userId,
                                   Long sessionId,
                                   String question,
                                   List<ChatMessage> history,
                                   HotQaCacheService.CachedQaEntry cached,
                                   long startMs) {
        List<CitationVO> cachedCitations = cached.getCitations() == null ? List.of() : cached.getCitations();
        String cachedAnswer = cached.getAnswer();
        sendEvent(emitter, cancelled, "citations", cachedCitations);
        if (cancelled.get()) {
            return;
        }

        // 快速分片推送缓存回答，保持流畅的打字机体验且总耗时 <150ms
        int step = 28;
        for (int i = 0; i < cachedAnswer.length(); i += step) {
            if (cancelled.get()) {
                return;
            }
            int end = Math.min(i + step, cachedAnswer.length());
            sendEvent(emitter, cancelled, "delta", Map.of("content", cachedAnswer.substring(i, end)));
            if (end < cachedAnswer.length()) {
                try {
                    Thread.sleep(8L);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
        }

        int latency = elapsedMs(startMs);
        ChatMessage assistantMsg = new ChatMessage();
        assistantMsg.setSessionId(sessionId);
        assistantMsg.setUserId(userId);
        assistantMsg.setRole("ASSISTANT");
        assistantMsg.setContent(cachedAnswer);
        assistantMsg.setCitationsJson(toJsonQuietly(cachedCitations));
        assistantMsg.setPromptTokens(0);
        assistantMsg.setCompletionTokens(0);
        assistantMsg.setLatencyMs(latency);
        assistantMsg.setCacheHit(1);
        assistantMsg.setCreatedAt(LocalDateTime.now());
        chatMessageMapper.insert(assistantMsg);

        ChatSession touch = new ChatSession();
        touch.setId(sessionId);
        touch.setUpdatedAt(LocalDateTime.now());
        chatSessionMapper.updateById(touch);

        saveUsageLog(userId, sessionId, 0, 0, latency, 1, 1, null);
        cacheRecentContext(sessionId, history, question, cachedAnswer);

        if (!cancelled.get()) {
            Map<String, Object> donePayload = new HashMap<>();
            donePayload.put("messageId", assistantMsg.getId());
            donePayload.put("sessionId", sessionId);
            donePayload.put("promptTokens", 0);
            donePayload.put("completionTokens", 0);
            donePayload.put("latencyMs", latency);
            donePayload.put("cacheHit", true);
            sendEvent(emitter, cancelled, "done", donePayload);
            completeQuietly(emitter);
        }
    }

    private ChatSession getOwnedSession(Long userId, Long sessionId) {
        ChatSession session = chatSessionMapper.selectById(sessionId);
        if (session == null || !userId.equals(session.getUserId())) {
            throw new BusinessException(ErrorCode.SESSION_NOT_FOUND);
        }
        return session;
    }

    private void ensureKbExistsAndAccessible(Long kbId) {
        UserContext.LoginUser currentUser = UserContext.get();
        if (currentUser != null) {
            kbPermissionService.assertCanAccessKb(currentUser, kbId);
            return;
        }
        if (kbBaseMapper.selectById(kbId) == null) {
            throw new BusinessException(ErrorCode.KB_NOT_FOUND);
        }
    }

    private Map<Long, String> loadKbNames() {
        List<KbBase> bases = kbBaseMapper.selectList(
                new LambdaQueryWrapper<KbBase>().select(KbBase::getId, KbBase::getName));
        Map<Long, String> map = new HashMap<>();
        for (KbBase kb : bases) {
            map.put(kb.getId(), kb.getName());
        }
        return map;
    }

    private ChatSessionVO toSessionVO(ChatSession session, Map<Long, String> kbNames) {
        ChatSessionVO vo = new ChatSessionVO();
        vo.setId(session.getId());
        vo.setKbId(session.getKbId());
        vo.setKbName(session.getKbId() == null ? "全部知识库" : kbNames.getOrDefault(session.getKbId(), "已删除知识库"));
        vo.setTitle(session.getTitle());
        vo.setCreatedAt(session.getCreatedAt());
        vo.setUpdatedAt(session.getUpdatedAt());
        return vo;
    }

    private List<ChatMessage> loadRecentHistory(Long sessionId) {
        List<ChatMessage> desc = chatMessageMapper.selectList(
                new LambdaQueryWrapper<ChatMessage>()
                        .eq(ChatMessage::getSessionId, sessionId)
                        .orderByDesc(ChatMessage::getId)
                        .last("LIMIT " + Math.max(2, historyMaxMessages)));
        List<ChatMessage> ordered = new ArrayList<>(desc);
        Collections.reverse(ordered);
        return ordered;
    }

    private void cacheRecentContext(Long sessionId, List<ChatMessage> history, String question, String answer) {
        try {
            List<Map<String, String>> compact = new ArrayList<>();
            for (ChatMessage m : history) {
                compact.add(Map.of(
                        "role", m.getRole(),
                        "content", truncate(m.getContent(), 400)
                ));
            }
            compact.add(Map.of("role", "USER", "content", truncate(question, 400)));
            compact.add(Map.of("role", "ASSISTANT", "content", truncate(answer, 400)));
            if (compact.size() > historyMaxMessages) {
                compact = compact.subList(compact.size() - historyMaxMessages, compact.size());
            }
            stringRedisTemplate.opsForValue().set(
                    REDIS_CTX_PREFIX + sessionId,
                    objectMapper.writeValueAsString(compact),
                    REDIS_CTX_TTL);
        } catch (Exception ex) {
            log.debug("Failed to cache chat context in Redis for sessionId={}: {}", sessionId, ex.getMessage());
        }
    }

    private List<CitationVO> toCitationVOs(List<RetrievedChunk> chunks) {
        List<CitationVO> list = new ArrayList<>(chunks.size());
        for (int i = 0; i < chunks.size(); i++) {
            RetrievedChunk c = chunks.get(i);
            String fullContent = c.getContent() == null ? "" : c.getContent();
            double displayScore = c.getVectorScore() > 0 ? c.getVectorScore() : c.getRrfScore();
            list.add(CitationVO.builder()
                    .index(i + 1)
                    .docId(c.getDocId())
                    .kbId(c.getKbId())
                    .fileName(c.getFileName())
                    .chunkId(c.getChunkId())
                    .chunkIndex(c.getChunkIndex())
                    .excerpt(truncate(fullContent.replaceAll("\\s+", " ").trim(), 140))
                    .content(fullContent)
                    .score(Math.round(displayScore * 1000.0) / 1000.0)
                    .hitSource(c.getHitSource())
                    .build());
        }
        return list;
    }

    private List<CitationVO> parseCitations(String json) {
        if (!StringUtils.hasText(json)) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception ex) {
            return List.of();
        }
    }

    private String toJsonQuietly(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception ex) {
            return "[]";
        }
    }

    private boolean isApiKeyConfigured() {
        return StringUtils.hasText(configuredApiKey)
                && !configuredApiKey.equals("sk-placeholder")
                && !configuredApiKey.equals("sk-your-deepseek-api-key")
                && configuredApiKey.length() > 10;
    }

    private void extractUsage(ChatResponse response, AtomicInteger promptTokens, AtomicInteger completionTokens) {
        if (response == null || response.getMetadata() == null) {
            return;
        }
        Usage usage = response.getMetadata().getUsage();
        if (usage == null) {
            return;
        }
        if (usage.getPromptTokens() != null && usage.getPromptTokens() > 0) {
            promptTokens.set(usage.getPromptTokens());
        }
        if (usage.getCompletionTokens() != null && usage.getCompletionTokens() > 0) {
            completionTokens.set(usage.getCompletionTokens());
        }
    }

    private String extractDeltaText(ChatResponse response) {
        if (response == null) {
            return "";
        }
        Generation gen = response.getResult();
        if (gen == null || gen.getOutput() == null) {
            return "";
        }
        String text = gen.getOutput().getText();
        return text == null ? "" : text;
    }

    private void sendEvent(SseEmitter emitter, AtomicBoolean cancelled, String eventName, Object payload) {
        if (cancelled.get()) {
            return;
        }
        try {
            String json = objectMapper.writeValueAsString(payload);
            emitter.send(SseEmitter.event().name(eventName).data(json));
        } catch (IOException | IllegalStateException ex) {
            cancelled.set(true);
            log.debug("SSE client disconnected during event '{}': {}", eventName, ex.getMessage());
        }
    }

    private void completeQuietly(SseEmitter emitter) {
        try {
            emitter.complete();
        } catch (Exception ignored) {
        }
    }

    private void saveUsageLog(Long userId,
                              Long sessionId,
                              int promptTokens,
                              int completionTokens,
                              int latencyMs,
                              int cacheHit,
                              int success,
                              String errorMsg) {
        try {
            ApiUsageLog logEntry = new ApiUsageLog();
            logEntry.setUserId(userId);
            logEntry.setSessionId(sessionId);
            logEntry.setModelName(modelName);
            logEntry.setPromptTokens(promptTokens);
            logEntry.setCompletionTokens(completionTokens);
            logEntry.setTotalTokens(promptTokens + completionTokens);
            logEntry.setLatencyMs(latencyMs);
            logEntry.setCacheHit(cacheHit);
            logEntry.setSuccess(success);
            logEntry.setErrorMsg(errorMsg == null ? null : truncate(errorMsg, 480));
            logEntry.setCreatedAt(LocalDateTime.now());
            apiUsageLogMapper.insert(logEntry);
        } catch (Exception ex) {
            log.warn("Failed to insert api_usage_log: {}", ex.getMessage());
        }
    }

    private int estimatePromptTokens(List<RetrievedChunk> chunks, List<ChatMessage> history, String question) {
        int chars = question.length() + 180;
        for (RetrievedChunk c : chunks) {
            chars += (c.getContent() == null ? 0 : c.getContent().length()) + 30;
        }
        for (ChatMessage m : history) {
            chars += Math.min(RagPromptBuilder.MAX_HISTORY_ASSISTANT_CHARS,
                    m.getContent() == null ? 0 : m.getContent().length());
        }
        return Math.max(1, (int) Math.ceil(chars * 0.7));
    }

    private int estimateTokens(String text) {
        if (!StringUtils.hasText(text)) {
            return 0;
        }
        return Math.max(1, (int) Math.ceil(text.length() * 0.7));
    }

    private int elapsedMs(long startMs) {
        return (int) Math.max(0L, System.currentTimeMillis() - startMs);
    }

    private String buildAutoTitle(String question) {
        String singleLine = question.replaceAll("\\s+", " ").trim();
        return truncate(singleLine, 24);
    }

    private String truncate(String text, int maxLen) {
        if (text == null) {
            return "";
        }
        if (text.length() <= maxLen) {
            return text;
        }
        return text.substring(0, maxLen) + "...";
    }

    private boolean isTransientNetworkError(Throwable ex) {
        Throwable cur = ex;
        while (cur != null) {
            if (cur instanceof IOException || cur instanceof TimeoutException) {
                return true;
            }
            String m = cur.getMessage();
            if (m != null && (m.contains("Connection reset")
                    || m.contains("Broken pipe")
                    || m.contains("EOF")
                    || m.contains("GOAWAY")
                    || m.contains("PrematureClose"))) {
                return true;
            }
            cur = cur.getCause();
        }
        return false;
    }

    private String formatLlmError(Throwable ex) {
        String msg = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
        if (msg.contains("401")) {
            return "DeepSeek API 鉴权失败（401），请检查 .env 中的 DEEPSEEK_API_KEY 是否正确。";
        }
        if (msg.contains("402")) {
            return "DeepSeek API 账户余额不足（402），请前往开放平台充值后重试。";
        }
        if (msg.contains("429")) {
            return "DeepSeek API 请求过于频繁（429），请稍后再试。";
        }
        if (msg.contains("Connection reset") || msg.contains("Broken pipe") || msg.contains("GOAWAY") || msg.contains("EOF")) {
            return "与 DeepSeek 服务的网络连接短暂中断（已自动重试仍失败），请稍后重新提问。";
        }
        if (msg.contains("timed out") || msg.contains("Timeout")) {
            return "请求 DeepSeek 服务超时，请检查网络或代理设置后重试。";
        }
        return "大模型服务调用异常：" + truncate(msg, 200);
    }
}
