package com.knowpulse.service;

import com.knowpulse.dto.ChatFavoriteVO;

import java.util.List;

public interface ChatFavoriteService {

    ChatFavoriteVO addFavorite(Long userId, Long messageId);

    void removeFavorite(Long userId, Long messageId);

    List<ChatFavoriteVO> listFavorites(Long userId, String keyword);
}
