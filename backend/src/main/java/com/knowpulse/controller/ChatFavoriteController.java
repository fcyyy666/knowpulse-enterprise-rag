package com.knowpulse.controller;

import com.knowpulse.common.Result;
import com.knowpulse.dto.ChatFavoriteVO;
import com.knowpulse.security.UserContext;
import com.knowpulse.service.ChatFavoriteService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "问答收藏")
@RestController
@RequestMapping("/api/chat")
@RequiredArgsConstructor
public class ChatFavoriteController {

    private final ChatFavoriteService chatFavoriteService;

    @Operation(summary = "收藏助手回答")
    @PostMapping("/messages/{messageId}/favorite")
    public Result<ChatFavoriteVO> addFavorite(@PathVariable Long messageId) {
        return Result.ok(chatFavoriteService.addFavorite(UserContext.getUserId(), messageId));
    }

    @Operation(summary = "取消收藏助手回答")
    @DeleteMapping("/messages/{messageId}/favorite")
    public Result<Void> removeFavorite(@PathVariable Long messageId) {
        chatFavoriteService.removeFavorite(UserContext.getUserId(), messageId);
        return Result.ok();
    }

    @Operation(summary = "查询我的收藏列表")
    @GetMapping("/favorites")
    public Result<List<ChatFavoriteVO>> listFavorites(@RequestParam(required = false) String keyword) {
        return Result.ok(chatFavoriteService.listFavorites(UserContext.getUserId(), keyword));
    }
}
