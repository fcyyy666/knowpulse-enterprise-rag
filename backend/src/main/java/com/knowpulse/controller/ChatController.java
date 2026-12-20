package com.knowpulse.controller;

import com.knowpulse.common.Result;
import com.knowpulse.dto.ChatMessageVO;
import com.knowpulse.dto.ChatSessionVO;
import com.knowpulse.dto.ChatStreamRequest;
import com.knowpulse.dto.CreateSessionRequest;
import com.knowpulse.dto.FeedbackRequest;
import com.knowpulse.dto.UpdateSessionRequest;
import com.knowpulse.security.UserContext;
import com.knowpulse.service.ChatService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;

@Tag(name = "智能问答与多轮会话")
@RestController
@RequestMapping("/api/chat")
@RequiredArgsConstructor
public class ChatController {

    private final ChatService chatService;

    @Operation(summary = "查询当前用户的会话列表")
    @GetMapping("/sessions")
    public Result<List<ChatSessionVO>> listSessions() {
        return Result.ok(chatService.listSessions(UserContext.getUserId()));
    }

    @Operation(summary = "创建新对话会话")
    @PostMapping("/sessions")
    public Result<ChatSessionVO> createSession(@Valid @RequestBody(required = false) CreateSessionRequest req) {
        return Result.ok(chatService.createSession(UserContext.getUserId(), req));
    }

    @Operation(summary = "更新会话标题或检索范围")
    @PutMapping("/sessions/{sessionId}")
    public Result<ChatSessionVO> updateSession(
            @PathVariable Long sessionId,
            @Valid @RequestBody UpdateSessionRequest req) {
        return Result.ok(chatService.updateSession(UserContext.getUserId(), sessionId, req));
    }

    @Operation(summary = "删除会话（级联删除消息与反馈）")
    @DeleteMapping("/sessions/{sessionId}")
    public Result<Void> deleteSession(@PathVariable Long sessionId) {
        chatService.deleteSession(UserContext.getUserId(), sessionId);
        return Result.ok();
    }

    @Operation(summary = "查询会话历史消息与引用来源")
    @GetMapping("/sessions/{sessionId}/messages")
    public Result<List<ChatMessageVO>> listMessages(@PathVariable Long sessionId) {
        return Result.ok(chatService.listMessages(UserContext.getUserId(), sessionId));
    }

    @Operation(summary = "发起混合检索 + DeepSeek SSE 流式问答")
    @PostMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamChat(
            @Valid @RequestBody ChatStreamRequest req,
            HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-cache");
        response.setHeader("X-Accel-Buffering", "no");
        return chatService.streamChat(UserContext.getUserId(), req);
    }

    @Operation(summary = "对助手回答提交点赞/点踩反馈")
    @PostMapping("/messages/{messageId}/feedback")
    public Result<Void> submitFeedback(
            @PathVariable Long messageId,
            @Valid @RequestBody FeedbackRequest req) {
        chatService.submitFeedback(UserContext.getUserId(), messageId, req);
        return Result.ok();
    }
}
