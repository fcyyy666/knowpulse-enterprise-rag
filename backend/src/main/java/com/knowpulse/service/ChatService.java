package com.knowpulse.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.knowpulse.dto.ChatFeedbackVO;
import com.knowpulse.dto.ChatMessageVO;
import com.knowpulse.dto.ChatSessionVO;
import com.knowpulse.dto.ChatStreamRequest;
import com.knowpulse.dto.CreateSessionRequest;
import com.knowpulse.dto.FeedbackRequest;
import com.knowpulse.dto.UpdateSessionRequest;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;

public interface ChatService {

    List<ChatSessionVO> listSessions(Long userId);

    ChatSessionVO createSession(Long userId, CreateSessionRequest req);

    ChatSessionVO updateSession(Long userId, Long sessionId, UpdateSessionRequest req);

    void deleteSession(Long userId, Long sessionId);

    List<ChatMessageVO> listMessages(Long userId, Long sessionId);

    SseEmitter streamChat(Long userId, ChatStreamRequest req);

    void submitFeedback(Long userId, Long messageId, FeedbackRequest req);

    IPage<ChatFeedbackVO> pageAdminFeedback(long pageNum, long pageSize, Integer rating, Integer status);

    void resolveFeedback(Long id, String handleRemark);

    default void resolveFeedback(Long id) {
        resolveFeedback(id, null);
    }
}
