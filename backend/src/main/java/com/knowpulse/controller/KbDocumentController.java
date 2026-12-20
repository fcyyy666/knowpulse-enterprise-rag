package com.knowpulse.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.knowpulse.common.Result;
import com.knowpulse.dto.KbDocChunkVO;
import com.knowpulse.dto.KbDocumentContentVO;
import com.knowpulse.dto.KbDocumentVO;
import com.knowpulse.security.RequireAdmin;
import com.knowpulse.security.UserContext;
import com.knowpulse.service.KbDocumentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@Tag(name = "知识库文档与切片管理")
@RestController
@RequestMapping("/api/kb")
@RequiredArgsConstructor
public class KbDocumentController {

    private final KbDocumentService kbDocumentService;

    @Operation(summary = "跨已授权知识库检索文档")
    @GetMapping("/documents/search")
    public Result<IPage<KbDocumentVO>> searchDocuments(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") long pageNum,
            @RequestParam(defaultValue = "10") long pageSize) {
        return Result.ok(kbDocumentService.searchAccessibleDocuments(keyword, pageNum, pageSize));
    }

    @Operation(summary = "分页查询知识库文档列表")
    @GetMapping("/{kbId}/documents")
    public Result<IPage<KbDocumentVO>> pageDocuments(
            @PathVariable Long kbId,
            @RequestParam(defaultValue = "1") long pageNum,
            @RequestParam(defaultValue = "10") long pageSize,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String parseStatus) {
        return Result.ok(kbDocumentService.pageDocuments(kbId, pageNum, pageSize, keyword, parseStatus));
    }

    @Operation(summary = "上传文档至 MinIO 并异步解析切片向量化")
    @RequireAdmin
    @PostMapping("/{kbId}/documents/upload")
    public Result<KbDocumentVO> uploadDocument(
            @PathVariable Long kbId,
            @RequestParam("file") MultipartFile file) {
        return Result.ok(kbDocumentService.uploadDocument(kbId, file, UserContext.getUserId()));
    }

    @Operation(summary = "重新解析文档")
    @RequireAdmin
    @PostMapping("/documents/{docId}/reparse")
    public Result<Void> reparseDocument(@PathVariable Long docId) {
        kbDocumentService.reparseDocument(docId);
        return Result.ok();
    }

    @Operation(summary = "删除文档（级联删除 MinIO 对象、切片与向量）")
    @RequireAdmin
    @DeleteMapping("/documents/{docId}")
    public Result<Void> deleteDocument(@PathVariable Long docId) {
        kbDocumentService.deleteDocument(docId);
        return Result.ok();
    }

    @Operation(summary = "查看文档切片列表")
    @RequireAdmin
    @GetMapping("/documents/{docId}/chunks")
    public Result<List<KbDocChunkVO>> listChunks(
            @PathVariable Long docId,
            @RequestParam(required = false) String keyword) {
        return Result.ok(kbDocumentService.listChunks(docId, keyword));
    }

    @Operation(summary = "在线阅读文档内容（受知识库权限控制）")
    @GetMapping("/documents/{docId}/content")
    public Result<KbDocumentContentVO> getDocumentContent(@PathVariable Long docId) {
        return Result.ok(kbDocumentService.getDocumentContent(docId));
    }

    @Operation(summary = "下载文档原文件（所有登录用户可用）")
    @GetMapping("/documents/{docId}/download")
    public void downloadDocument(@PathVariable Long docId, HttpServletResponse response) {
        kbDocumentService.downloadDocument(docId, response);
    }
}
