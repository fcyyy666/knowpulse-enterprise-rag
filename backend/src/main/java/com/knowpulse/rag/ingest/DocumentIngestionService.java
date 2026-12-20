package com.knowpulse.rag.ingest;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.knowpulse.entity.KbBase;
import com.knowpulse.entity.KbDocChunk;
import com.knowpulse.entity.KbDocument;
import com.knowpulse.mapper.KbBaseMapper;
import com.knowpulse.mapper.KbDocChunkMapper;
import com.knowpulse.mapper.KbDocumentMapper;
import com.knowpulse.rag.governance.HotQaCacheService;
import com.knowpulse.storage.FileStorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.redis.RedisVectorStore;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentIngestionService {

    private static final int VECTOR_BATCH_SIZE = 16;

    private final KbDocumentMapper kbDocumentMapper;
    private final KbDocChunkMapper kbDocChunkMapper;
    private final KbBaseMapper kbBaseMapper;
    private final FileStorageService fileStorageService;
    private final DocumentParser documentParser;
    private final TextChunker textChunker;
    private final RedisVectorStore redisVectorStore;
    private final HotQaCacheService hotQaCacheService;

    @Async("docParseExecutor")
    public void processDocumentAsync(Long docId) {
        processDocumentSync(docId);
    }

    public void processDocumentSync(Long docId) {
        KbDocument doc = kbDocumentMapper.selectById(docId);
        if (doc == null) {
            log.warn("Skip ingestion: document not found docId={}", docId);
            return;
        }
        log.info("Start async ingestion docId={}, fileName={}", docId, doc.getFileName());
        updateDocStatus(docId, "PROCESSING", 0, null);

        try {
            byte[] fileBytes;
            try (InputStream is = fileStorageService.download(doc.getMinioObjectKey())) {
                fileBytes = is.readAllBytes();
            }

            String rawText = documentParser.parse(fileBytes, doc.getFileType());
            List<String> chunkTexts = textChunker.split(rawText);
            if (chunkTexts.isEmpty()) {
                updateDocStatus(docId, "FAILED", 0, "文档未提取到有效文本内容");
                refreshKbStats(doc.getKbId());
                return;
            }

            // 清理历史切片与向量（支持重解析幂等）
            deleteDocumentVectors(docId);
            kbDocChunkMapper.delete(new LambdaQueryWrapper<KbDocChunk>().eq(KbDocChunk::getDocId, docId));

            List<Document> vectorDocs = new ArrayList<>(chunkTexts.size());
            for (int i = 0; i < chunkTexts.size(); i++) {
                String content = chunkTexts.get(i);
                String vectorId = UUID.randomUUID().toString();

                KbDocChunk chunk = new KbDocChunk();
                chunk.setKbId(doc.getKbId());
                chunk.setDocId(docId);
                chunk.setChunkIndex(i);
                chunk.setContent(content);
                chunk.setCharCount(content.length());
                chunk.setVectorId(vectorId);
                kbDocChunkMapper.insert(chunk);

                Map<String, Object> metadata = new HashMap<>();
                metadata.put("kbId", String.valueOf(doc.getKbId()));
                metadata.put("docId", String.valueOf(docId));
                metadata.put("chunkId", chunk.getId());
                metadata.put("chunkIndex", i);
                metadata.put("fileName", doc.getFileName());
                vectorDocs.add(new Document(vectorId, content, metadata));
            }

            for (int from = 0; from < vectorDocs.size(); from += VECTOR_BATCH_SIZE) {
                int to = Math.min(from + VECTOR_BATCH_SIZE, vectorDocs.size());
                redisVectorStore.add(vectorDocs.subList(from, to));
            }

            updateDocStatus(docId, "COMPLETED", chunkTexts.size(), null);
            refreshKbStats(doc.getKbId());
            hotQaCacheService.evictByKbId(doc.getKbId());
            log.info("Finished ingestion docId={}, chunks={}", docId, chunkTexts.size());
        } catch (Throwable ex) {
            log.error("Document ingestion failed docId={}", docId, ex);
            String msg = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
            if (msg.length() > 900) {
                msg = msg.substring(0, 900);
            }
            updateDocStatus(docId, "FAILED", 0, msg);
            refreshKbStats(doc.getKbId());
        }
    }

    public void deleteDocumentVectors(Long docId) {
        List<KbDocChunk> chunks = kbDocChunkMapper.selectList(
                new LambdaQueryWrapper<KbDocChunk>()
                        .select(KbDocChunk::getVectorId)
                        .eq(KbDocChunk::getDocId, docId));
        List<String> vectorIds = chunks.stream()
                .map(KbDocChunk::getVectorId)
                .filter(StringUtils::hasText)
                .toList();
        if (vectorIds.isEmpty()) {
            return;
        }
        try {
            redisVectorStore.delete(vectorIds);
        } catch (Exception ex) {
            log.warn("Failed to delete vectors from Redis for docId={}: {}", docId, ex.getMessage());
        }
    }

    public void refreshKbStats(Long kbId) {
        List<KbDocument> docs = kbDocumentMapper.selectList(
                new LambdaQueryWrapper<KbDocument>()
                        .select(KbDocument::getChunkCount)
                        .eq(KbDocument::getKbId, kbId));
        int docCount = docs.size();
        int chunkCount = docs.stream()
                .mapToInt(d -> d.getChunkCount() == null ? 0 : d.getChunkCount())
                .sum();
        KbBase update = new KbBase();
        update.setId(kbId);
        update.setDocCount(docCount);
        update.setChunkCount(chunkCount);
        kbBaseMapper.updateById(update);
    }

    private void updateDocStatus(Long docId, String status, int chunkCount, String errorMsg) {
        KbDocument update = new KbDocument();
        update.setId(docId);
        update.setParseStatus(status);
        update.setChunkCount(chunkCount);
        update.setErrorMsg(errorMsg == null ? "" : errorMsg);
        kbDocumentMapper.updateById(update);
    }
}
