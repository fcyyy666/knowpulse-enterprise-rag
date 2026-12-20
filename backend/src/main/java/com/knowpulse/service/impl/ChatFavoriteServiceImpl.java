package com.knowpulse.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.knowpulse.common.BusinessException;
import com.knowpulse.common.ErrorCode;
import com.knowpulse.dto.ChatFavoriteVO;
import com.knowpulse.entity.ChatFavorite;
import com.knowpulse.entity.ChatMessage;
import com.knowpulse.mapper.ChatFavoriteMapper;
import com.knowpulse.mapper.ChatMessageMapper;
import com.knowpulse.service.ChatFavoriteService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ChatFavoriteServiceImpl implements ChatFavoriteService {

    private final ChatFavoriteMapper chatFavoriteMapper;
    private final ChatMessageMapper chatMessageMapper;

    @Override
    public ChatFavoriteVO addFavorite(Long userId, Long messageId) {
        ChatMessage assistantMsg = chatMessageMapper.selectById(messageId);
        if (assistantMsg == null
                || !userId.equals(assistantMsg.getUserId())
                || !"ASSISTANT".equalsIgnoreCase(assistantMsg.getRole())) {
            throw new BusinessException(ErrorCode.MESSAGE_NOT_FOUND);
        }

        ChatFavorite existing = chatFavoriteMapper.selectOne(
                new LambdaQueryWrapper<ChatFavorite>()
                        .eq(ChatFavorite::getUserId, userId)
                        .eq(ChatFavorite::getMessageId, messageId));
        if (existing != null) {
            return toVO(existing);
        }

        ChatMessage userQuestionMsg = chatMessageMapper.selectOne(
                new LambdaQueryWrapper<ChatMessage>()
                        .eq(ChatMessage::getSessionId, assistantMsg.getSessionId())
                        .eq(ChatMessage::getRole, "USER")
                        .lt(ChatMessage::getId, assistantMsg.getId())
                        .orderByDesc(ChatMessage::getId)
                        .last("LIMIT 1"));

        String question = userQuestionMsg != null && StringUtils.hasText(userQuestionMsg.getContent())
                ? truncate(userQuestionMsg.getContent().trim(), 200)
                : "知识库智能问答";
        String answerPreview = truncate(
                assistantMsg.getContent() == null ? "" : assistantMsg.getContent().trim(), 500);

        ChatFavorite fav = new ChatFavorite();
        fav.setUserId(userId);
        fav.setSessionId(assistantMsg.getSessionId());
        fav.setMessageId(messageId);
        fav.setQuestion(question);
        fav.setAnswerPreview(answerPreview);
        fav.setCreatedAt(LocalDateTime.now());
        chatFavoriteMapper.insert(fav);
        return toVO(fav);
    }

    @Override
    public void removeFavorite(Long userId, Long messageId) {
        chatFavoriteMapper.delete(
                new LambdaQueryWrapper<ChatFavorite>()
                        .eq(ChatFavorite::getUserId, userId)
                        .eq(ChatFavorite::getMessageId, messageId));
    }

    @Override
    public List<ChatFavoriteVO> listFavorites(Long userId, String keyword) {
        LambdaQueryWrapper<ChatFavorite> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(ChatFavorite::getUserId, userId);
        if (StringUtils.hasText(keyword)) {
            String kw = keyword.trim();
            wrapper.and(w -> w.like(ChatFavorite::getQuestion, kw)
                    .or()
                    .like(ChatFavorite::getAnswerPreview, kw));
        }
        wrapper.orderByDesc(ChatFavorite::getCreatedAt).orderByDesc(ChatFavorite::getId);
        return chatFavoriteMapper.selectList(wrapper).stream().map(this::toVO).toList();
    }

    private ChatFavoriteVO toVO(ChatFavorite fav) {
        return new ChatFavoriteVO(
                fav.getId(),
                fav.getSessionId(),
                fav.getMessageId(),
                fav.getQuestion(),
                fav.getAnswerPreview(),
                fav.getCreatedAt()
        );
    }

    private String truncate(String val, int maxLen) {
        if (val == null || val.length() <= maxLen) {
            return val == null ? "" : val;
        }
        return val.substring(0, maxLen) + "...";
    }
}
