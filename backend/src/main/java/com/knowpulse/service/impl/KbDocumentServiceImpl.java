package com.knowpulse.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.knowpulse.common.BusinessException;
import com.knowpulse.common.ErrorCode;
import com.knowpulse.dto.KbDocChunkVO;
import com.knowpulse.dto.KbDocumentContentVO;
import com.knowpulse.dto.KbDocumentVO;
import com.knowpulse.entity.KbBase;
import com.knowpulse.entity.KbDocChunk;
import com.knowpulse.entity.KbDocument;
import com.knowpulse.mapper.KbBaseMapper;
import com.knowpulse.mapper.KbDocChunkMapper;
import com.knowpulse.mapper.KbDocumentMapper;
import com.knowpulse.rag.governance.HotQaCacheService;
import com.knowpulse.rag.ingest.DocumentIngestionService;
import com.knowpulse.rag.ingest.DocumentParser;
import com.knowpulse.security.KbPermissionService;
import com.knowpulse.security.UserContext;
import com.knowpulse.service.AuditLogService;
import com.knowpulse.service.KbDocumentService;
import com.knowpulse.storage.FileStorageService;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class KbDocumentServiceImpl implements KbDocumentService {

    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("pdf", "docx", "md", "txt");

    private final KbBaseMapper kbBaseMapper;
    private final KbDocumentMapper kbDocumentMapper;
    private final KbDocChunkMapper kbDocChunkMapper;
    private final FileStorageService fileStorageService;
    private final DocumentIngestionService documentIngestionService;
    private final DocumentParser documentParser;
    private final HotQaCacheService hotQaCacheService;
    private final KbPermissionService kbPermissionService;
    private final AuditLogService auditLogService;

    @Override
    public IPage<KbDocumentVO> pageDocuments(Long kbId, long pageNum, long pageSize, String keyword, String parseStatus) {
        UserContext.LoginUser currentUser = UserContext.get();
        if (currentUser != null) {
            kbPermissionService.assertCanAccessKb(currentUser, kbId);
        }
        Page<KbDocument> page = new Page<>(pageNum, pageSize);
        LambdaQueryWrapper<KbDocument> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(KbDocument::getKbId, kbId);
        if (StringUtils.hasText(keyword)) {
            wrapper.like(KbDocument::getFileName, keyword.trim());
        }
        boolean isAdmin = currentUser == null || "ADMIN".equalsIgnoreCase(currentUser.getRole());
        if (!isAdmin) {
            wrapper.eq(KbDocument::getParseStatus, "COMPLETED");
        } else if (StringUtils.hasText(parseStatus)) {
            wrapper.eq(KbDocument::getParseStatus, parseStatus.trim().toUpperCase(Locale.ROOT));
        }
        wrapper.orderByDesc(KbDocument::getCreatedAt).orderByDesc(KbDocument::getId);
        return kbDocumentMapper.selectPage(page, wrapper).convert(this::toVO);
    }

    @Override
    public IPage<KbDocumentVO> searchAccessibleDocuments(String keyword, long pageNum, long pageSize) {
        UserContext.LoginUser currentUser = UserContext.get();
        List<Long> authorizedKbIds = kbPermissionService.getAccessibleKbIds(currentUser);
        Page<KbDocument> page = new Page<>(pageNum, pageSize);
        if (authorizedKbIds == null || authorizedKbIds.isEmpty()) {
            return new Page<KbDocumentVO>(pageNum, pageSize, 0).setRecords(List.of());
        }
        LambdaQueryWrapper<KbDocument> wrapper = new LambdaQueryWrapper<>();
        wrapper.in(KbDocument::getKbId, authorizedKbIds)
                .eq(KbDocument::getParseStatus, "COMPLETED");
        if (StringUtils.hasText(keyword)) {
            wrapper.like(KbDocument::getFileName, keyword.trim());
        }
        wrapper.orderByDesc(KbDocument::getUpdatedAt).orderByDesc(KbDocument::getId);
        IPage<KbDocument> docPage = kbDocumentMapper.selectPage(page, wrapper);

        List<Long> kbIds = docPage.getRecords().stream()
                .map(KbDocument::getKbId)
                .distinct()
                .toList();
        Map<Long, String> kbNameMap = kbIds.isEmpty()
                ? Map.of()
                : kbBaseMapper.selectBatchIds(kbIds).stream()
                .collect(Collectors.toMap(KbBase::getId, KbBase::getName, (a, b) -> a));

        return docPage.convert(doc -> {
            KbDocumentVO vo = toVO(doc);
            vo.setKbName(kbNameMap.getOrDefault(doc.getKbId(), ""));
            return vo;
        });
    }

    @Override
    public KbDocumentVO uploadDocument(Long kbId, MultipartFile file, Long uploaderId) {
        KbBase kb = kbBaseMapper.selectById(kbId);
        if (kb == null) {
            throw new BusinessException(ErrorCode.KB_NOT_FOUND);
        }
        if (file == null || file.isEmpty()) {
            throw new BusinessException(ErrorCode.EMPTY_FILE);
        }

        String originalName = file.getOriginalFilename();
        if (!StringUtils.hasText(originalName)) {
            throw new BusinessException(ErrorCode.UNSUPPORTED_FILE_TYPE);
        }
        // Strip any client path prefix
        originalName = originalName.replace("\\", "/");
        int slashIdx = originalName.lastIndexOf('/');
        if (slashIdx >= 0) {
            originalName = originalName.substring(slashIdx + 1);
        }

        String ext = extractExtension(originalName);
        if (!ALLOWED_EXTENSIONS.contains(ext)) {
            throw new BusinessException(ErrorCode.UNSUPPORTED_FILE_TYPE);
        }

        String safeName = originalName.replaceAll("[\\r\\n\"\\\\/]+", "_");
        String objectKey = String.format("kb/%d/%s_%s", kbId, UUID.randomUUID().toString().replace("-", ""), safeName);
        String contentType = StringUtils.hasText(file.getContentType())
                ? file.getContentType()
                : "application/octet-stream";

        try (InputStream is = file.getInputStream()) {
            fileStorageService.upload(objectKey, is, file.getSize(), contentType);
        } catch (IOException ex) {
            throw new BusinessException(ErrorCode.STORAGE_ERROR, "读取上传文件失败");
        }

        // 同知识库下存在同名文档时，执行覆盖更新（清理旧对象并重切分向量，防止新旧版本并存污染检索）
        KbDocument existingDoc = kbDocumentMapper.selectOne(new LambdaQueryWrapper<KbDocument>()
                .eq(KbDocument::getKbId, kbId)
                .eq(KbDocument::getFileName, originalName)
                .orderByDesc(KbDocument::getId)
                .last("LIMIT 1"));

        UserContext.LoginUser currentUser = UserContext.get();
        if (existingDoc != null) {
            String oldObjectKey = existingDoc.getMinioObjectKey();
            KbDocument update = new KbDocument();
            update.setId(existingDoc.getId());
            update.setFileType(ext);
            update.setFileSize(file.getSize());
            update.setMinioBucket(fileStorageService.getBucket());
            update.setMinioObjectKey(objectKey);
            update.setParseStatus("PENDING");
            update.setChunkCount(0);
            update.setErrorMsg("");
            update.setUploaderId(uploaderId);
            update.setUpdatedAt(LocalDateTime.now());
            kbDocumentMapper.updateById(update);

            if (StringUtils.hasText(oldObjectKey) && !oldObjectKey.equals(objectKey)) {
                try {
                    fileStorageService.delete(oldObjectKey);
                } catch (Exception ex) {
                    log.warn("Best-effort old MinIO delete failed for key={}: {}", oldObjectKey, ex.getMessage());
                }
            }
            hotQaCacheService.evictByKbId(kbId);
            documentIngestionService.refreshKbStats(kbId);
            documentIngestionService.processDocumentAsync(existingDoc.getId());

            auditLogService.log(
                    uploaderId,
                    currentUser != null ? currentUser.getUsername() : "admin",
                    "DOC",
                    "OVERWRITE_DOC",
                    "KB_DOCUMENT",
                    String.valueOf(existingDoc.getId()),
                    String.format("覆盖更新知识库 #%d 同名文档：%s", kbId, originalName),
                    null,
                    true
            );
            return toVO(kbDocumentMapper.selectById(existingDoc.getId()));
        }

        KbDocument doc = new KbDocument();
        doc.setKbId(kbId);
        doc.setFileName(originalName);
        doc.setFileType(ext);
        doc.setFileSize(file.getSize());
        doc.setMinioBucket(fileStorageService.getBucket());
        doc.setMinioObjectKey(objectKey);
        doc.setParseStatus("PENDING");
        doc.setChunkCount(0);
        doc.setErrorMsg("");
        doc.setUploaderId(uploaderId);
        kbDocumentMapper.insert(doc);

        documentIngestionService.refreshKbStats(kbId);
        documentIngestionService.processDocumentAsync(doc.getId());

        auditLogService.log(
                uploaderId,
                currentUser != null ? currentUser.getUsername() : "admin",
                "DOC",
                "UPLOAD_DOC",
                "KB_DOCUMENT",
                String.valueOf(doc.getId()),
                String.format("上传文档至知识库 #%d：%s", kbId, originalName),
                null,
                true
        );

        return toVO(kbDocumentMapper.selectById(doc.getId()));
    }

    @Override
    public void reparseDocument(Long docId) {
        KbDocument doc = kbDocumentMapper.selectById(docId);
        if (doc == null) {
            throw new BusinessException(ErrorCode.DOC_NOT_FOUND);
        }
        KbDocument update = new KbDocument();
        update.setId(docId);
        update.setParseStatus("PENDING");
        update.setErrorMsg("");
        kbDocumentMapper.updateById(update);

        documentIngestionService.processDocumentAsync(docId);

        UserContext.LoginUser currentUser = UserContext.get();
        auditLogService.log(
                currentUser != null ? currentUser.getUserId() : null,
                currentUser != null ? currentUser.getUsername() : "admin",
                "DOC",
                "REPARSE_DOC",
                "KB_DOCUMENT",
                String.valueOf(docId),
                "重新解析文档：" + doc.getFileName(),
                null,
                true
        );
    }

    @Override
    public void deleteDocument(Long docId) {
        KbDocument doc = kbDocumentMapper.selectById(docId);
        if (doc == null) {
            throw new BusinessException(ErrorCode.DOC_NOT_FOUND);
        }
        documentIngestionService.deleteDocumentVectors(docId);
        kbDocChunkMapper.delete(new LambdaQueryWrapper<KbDocChunk>().eq(KbDocChunk::getDocId, docId));
        try {
            fileStorageService.delete(doc.getMinioObjectKey());
        } catch (Exception ex) {
            log.warn("Best-effort MinIO delete failed for key={}: {}", doc.getMinioObjectKey(), ex.getMessage());
        }
        kbDocumentMapper.deleteById(docId);
        documentIngestionService.refreshKbStats(doc.getKbId());
        hotQaCacheService.evictByKbId(doc.getKbId());

        UserContext.LoginUser currentUser = UserContext.get();
        auditLogService.log(
                currentUser != null ? currentUser.getUserId() : null,
                currentUser != null ? currentUser.getUsername() : "admin",
                "DOC",
                "DELETE_DOC",
                "KB_DOCUMENT",
                String.valueOf(docId),
                "删除文档：" + doc.getFileName(),
                null,
                true
        );
    }

    @Override
    public List<KbDocChunkVO> listChunks(Long docId, String keyword) {
        KbDocument doc = kbDocumentMapper.selectById(docId);
        if (doc == null) {
            throw new BusinessException(ErrorCode.DOC_NOT_FOUND);
        }
        LambdaQueryWrapper<KbDocChunk> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(KbDocChunk::getDocId, docId);
        if (StringUtils.hasText(keyword)) {
            wrapper.like(KbDocChunk::getContent, keyword.trim());
        }
        wrapper.orderByAsc(KbDocChunk::getChunkIndex);
        return kbDocChunkMapper.selectList(wrapper).stream()
                .map(c -> new KbDocChunkVO(
                        c.getId(),
                        c.getDocId(),
                        c.getChunkIndex(),
                        c.getContent(),
                        c.getCharCount(),
                        c.getVectorId(),
                        c.getCreatedAt()
                ))
                .toList();
    }

    @Override
    public KbDocumentContentVO getDocumentContent(Long docId) {
        KbDocument doc = kbDocumentMapper.selectById(docId);
        if (doc == null) {
            throw new BusinessException(ErrorCode.DOC_NOT_FOUND);
        }
        UserContext.LoginUser currentUser = UserContext.get();
        KbBase kb;
        if (currentUser != null) {
            kb = kbPermissionService.assertCanAccessKb(currentUser, doc.getKbId());
            if (!"ADMIN".equalsIgnoreCase(currentUser.getRole())
                    && !"COMPLETED".equalsIgnoreCase(doc.getParseStatus())) {
                throw new BusinessException(ErrorCode.DOC_NOT_FOUND);
            }
        } else {
            kb = kbBaseMapper.selectById(doc.getKbId());
        }

        List<KbDocChunk> chunks = kbDocChunkMapper.selectList(
                new LambdaQueryWrapper<KbDocChunk>()
                        .eq(KbDocChunk::getDocId, docId)
                        .orderByAsc(KbDocChunk::getChunkIndex));
        List<KbDocChunkVO> chunkVOs = chunks.stream()
                .map(c -> new KbDocChunkVO(
                        c.getId(),
                        c.getDocId(),
                        c.getChunkIndex(),
                        c.getContent(),
                        c.getCharCount(),
                        c.getVectorId(),
                        c.getCreatedAt()
                ))
                .toList();
        String fullContent = null;
        if (StringUtils.hasText(doc.getMinioObjectKey())) {
            try (InputStream is = fileStorageService.download(doc.getMinioObjectKey())) {
                byte[] bytes = is.readAllBytes();
                String parsed = documentParser.parse(bytes, doc.getFileType());
                if (StringUtils.hasText(parsed)) {
                    fullContent = parsed;
                }
            } catch (Exception ex) {
                log.debug("Fallback to chunk-joined fullContent for docId={}: {}", docId, ex.getMessage());
            }
        }
        if (!StringUtils.hasText(fullContent)) {
            fullContent = chunks.stream()
                    .map(KbDocChunk::getContent)
                    .filter(StringUtils::hasText)
                    .collect(Collectors.joining("\n\n"));
        }
        return new KbDocumentContentVO(
                doc.getId(),
                doc.getKbId(),
                kb != null ? kb.getName() : "未知知识库",
                doc.getFileName(),
                doc.getFileType(),
                doc.getFileSize(),
                doc.getChunkCount() == null ? 0 : doc.getChunkCount(),
                doc.getCreatedAt(),
                fullContent,
                chunkVOs
        );
    }

    @Override
    public void downloadDocument(Long docId, HttpServletResponse response) {
        KbDocument doc = kbDocumentMapper.selectById(docId);
        if (doc == null) {
            throw new BusinessException(ErrorCode.DOC_NOT_FOUND);
        }
        UserContext.LoginUser currentUser = UserContext.get();
        if (currentUser != null) {
            kbPermissionService.assertCanAccessKb(currentUser, doc.getKbId());
        }
        String encodedName = URLEncoder.encode(doc.getFileName(), StandardCharsets.UTF_8)
                .replace("+", "%20");
        response.setContentType("application/octet-stream");
        response.setHeader("Content-Disposition", "attachment; filename*=UTF-8''" + encodedName);
        if (doc.getFileSize() != null && doc.getFileSize() > 0) {
            response.setContentLengthLong(doc.getFileSize());
        }
        try (InputStream is = fileStorageService.download(doc.getMinioObjectKey());
             OutputStream os = response.getOutputStream()) {
            is.transferTo(os);
            os.flush();
        } catch (IOException ex) {
            throw new BusinessException(ErrorCode.STORAGE_ERROR, "下载文件流传输失败");
        }
    }

    private String extractExtension(String filename) {
        int dot = filename.lastIndexOf('.');
        if (dot < 0 || dot == filename.length() - 1) {
            return "";
        }
        return filename.substring(dot + 1).toLowerCase(Locale.ROOT).trim();
    }

    private KbDocumentVO toVO(KbDocument doc) {
        return new KbDocumentVO(
                doc.getId(),
                doc.getKbId(),
                doc.getFileName(),
                doc.getFileType(),
                doc.getFileSize(),
                doc.getParseStatus(),
                doc.getChunkCount() == null ? 0 : doc.getChunkCount(),
                doc.getErrorMsg(),
                doc.getCreatedAt(),
                doc.getUpdatedAt()
        );
    }
}
