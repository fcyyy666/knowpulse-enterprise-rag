package com.knowpulse.rag.retrieve;

import com.knowpulse.entity.KbDocument;
import com.knowpulse.mapper.KbDocChunkMapper;
import com.knowpulse.mapper.KbDocumentMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.ai.vectorstore.redis.RedisVectorStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 混合检索引擎：Redis Stack 向量检索 + MySQL ngram FULLTEXT/LIKE 关键词检索 + RRF 融合。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class HybridRetrievalService {

    private final RedisVectorStore redisVectorStore;
    private final KbDocChunkMapper kbDocChunkMapper;
    private final KbDocumentMapper kbDocumentMapper;

    @Value("${knowpulse.rag.vector-top-k:8}")
    private int vectorTopK;

    @Value("${knowpulse.rag.keyword-top-k:8}")
    private int keywordTopK;

    @Value("${knowpulse.rag.final-top-k:4}")
    private int finalTopK;

    @Value("${knowpulse.rag.min-vector-score:0.38}")
    private double minVectorScore;

    @Value("${knowpulse.rag.rrf-k:60}")
    private int rrfK;

    public List<RetrievedChunk> retrieve(String query, Long kbId) {
        return retrieve(query, kbId, null);
    }

    public List<RetrievedChunk> retrieve(String query, Long kbId, List<Long> allowedKbIds) {
        if (!StringUtils.hasText(query)) {
            return List.of();
        }
        List<Long> effectiveKbIds = resolveEffectiveKbIds(kbId, allowedKbIds);
        if (effectiveKbIds != null && effectiveKbIds.isEmpty()) {
            return List.of();
        }
        String trimmedQuery = query.trim();

        List<RetrievedChunk> vectorHits = searchVector(trimmedQuery, effectiveKbIds);
        List<RetrievedChunk> keywordHits = searchKeyword(trimmedQuery, effectiveKbIds);

        List<RetrievedChunk> fused = RrfFusion.fuse(vectorHits, keywordHits, rrfK, finalTopK);
        log.info("Hybrid retrieve query='{}', kbId={}, effectiveKbIds={}, vectorHits={}, keywordHits={}, fused={}",
                trimmedQuery.length() > 40 ? trimmedQuery.substring(0, 40) + "..." : trimmedQuery,
                kbId, effectiveKbIds, vectorHits.size(), keywordHits.size(), fused.size());
        return fused;
    }

    private List<Long> resolveEffectiveKbIds(Long kbId, List<Long> allowedKbIds) {
        if (kbId != null) {
            if (allowedKbIds != null && !allowedKbIds.contains(kbId)) {
                return List.of();
            }
            return List.of(kbId);
        }
        return allowedKbIds;
    }

    private List<RetrievedChunk> searchVector(String query, List<Long> effectiveKbIds) {
        try {
            int topK = (effectiveKbIds != null && effectiveKbIds.size() > 1)
                    ? Math.max(vectorTopK * 2, 16)
                    : vectorTopK;
            SearchRequest.Builder builder = SearchRequest.builder()
                    .query(query)
                    .topK(topK)
                    .similarityThreshold(minVectorScore);
            if (effectiveKbIds != null) {
                if (effectiveKbIds.size() == 1) {
                    builder.filterExpression(new FilterExpressionBuilder()
                            .eq("kbId", String.valueOf(effectiveKbIds.get(0)))
                            .build());
                } else {
                    Object[] kbValues = effectiveKbIds.stream().map(String::valueOf).toArray();
                    builder.filterExpression(new FilterExpressionBuilder()
                            .in("kbId", kbValues)
                            .build());
                }
            }
            List<Document> docs = redisVectorStore.similaritySearch(builder.build());
            if (docs == null || docs.isEmpty()) {
                return List.of();
            }

            Set<Long> docIds = new HashSet<>();
            List<RetrievedChunk> rawHits = new ArrayList<>(docs.size());
            for (Document doc : docs) {
                Map<String, Object> meta = doc.getMetadata();
                Long chunkId = parseLong(meta.get("chunkId"));
                Long docId = parseLong(meta.get("docId"));
                Long hitKbId = parseLong(meta.get("kbId"));
                Integer chunkIndex = parseInt(meta.get("chunkIndex"));
                String fileName = meta.get("fileName") == null ? "未知文档" : String.valueOf(meta.get("fileName"));
                double score = doc.getScore() == null ? 0.0 : doc.getScore();
                if (chunkId == null || docId == null) {
                    continue;
                }
                if (score < minVectorScore) {
                    continue;
                }
                docIds.add(docId);
                rawHits.add(RetrievedChunk.builder()
                        .chunkId(chunkId)
                        .docId(docId)
                        .kbId(hitKbId)
                        .chunkIndex(chunkIndex == null ? 0 : chunkIndex)
                        .fileName(fileName)
                        .content(doc.getText())
                        .vectorScore(score)
                        .hitSource("VECTOR")
                        .build());
            }
            if (rawHits.isEmpty()) {
                return List.of();
            }

            // 过滤掉已删除或非 COMPLETED 的文档，并在 Java 层二次严格校验权限范围
            Set<Long> allowedSet = effectiveKbIds == null ? null : new HashSet<>(effectiveKbIds);
            Map<Long, KbDocument> validDocs = new HashMap<>();
            for (KbDocument d : kbDocumentMapper.selectBatchIds(docIds)) {
                if ("COMPLETED".equalsIgnoreCase(d.getParseStatus())
                        && (allowedSet == null || allowedSet.contains(d.getKbId()))) {
                    validDocs.put(d.getId(), d);
                }
            }
            List<RetrievedChunk> validHits = new ArrayList<>();
            for (RetrievedChunk hit : rawHits) {
                KbDocument d = validDocs.get(hit.getDocId());
                if (d != null) {
                    hit.setFileName(d.getFileName());
                    hit.setKbId(d.getKbId());
                    validHits.add(hit);
                }
            }
            validHits.sort(Comparator.comparingDouble(RetrievedChunk::getVectorScore).reversed());
            return validHits;
        } catch (Exception ex) {
            log.warn("Vector retrieval failed, fallback to keyword retrieval: {}", ex.getMessage());
            return List.of();
        }
    }

    private List<RetrievedChunk> searchKeyword(String query, List<Long> effectiveKbIds) {
        Map<Long, RetrievedChunk> merged = new LinkedHashMap<>();
        try {
            // 1) 精确技术词 / 错误码 LIKE 召回兜底（最多 3 个词）
            List<String> exactTokens = RrfFusion.extractExactTokens(query);
            int tokenLimit = Math.min(3, exactTokens.size());
            for (int i = 0; i < tokenLimit; i++) {
                String token = exactTokens.get(i);
                List<ChunkKeywordHit> likeHits = effectiveKbIds == null
                        ? kbDocChunkMapper.searchByLike(null, token, keywordTopK)
                        : kbDocChunkMapper.searchByLikeInKbs(effectiveKbIds, token, keywordTopK);
                for (ChunkKeywordHit hit : likeHits) {
                    mergeKeywordHit(merged, hit, 2.0);
                }
            }

            // 2) 清洗停用词后的 MySQL ngram 全文检索
            String cleaned = RrfFusion.cleanQueryForKeyword(query);
            if (cleaned.length() >= 2) {
                List<ChunkKeywordHit> ftHits = effectiveKbIds == null
                        ? kbDocChunkMapper.searchByFullText(null, cleaned, keywordTopK)
                        : kbDocChunkMapper.searchByFullTextInKbs(effectiveKbIds, cleaned, keywordTopK);
                for (ChunkKeywordHit hit : ftHits) {
                    double score = hit.getScore() == null ? 0.0 : hit.getScore();
                    mergeKeywordHit(merged, hit, score);
                }
            }
        } catch (Exception ex) {
            log.warn("Keyword retrieval failed: {}", ex.getMessage());
        }

        List<RetrievedChunk> result = new ArrayList<>(merged.values());
        result.sort(Comparator.comparingDouble(RetrievedChunk::getKeywordScore).reversed());
        if (result.size() > keywordTopK) {
            return new ArrayList<>(result.subList(0, keywordTopK));
        }
        return result;
    }

    private void mergeKeywordHit(Map<Long, RetrievedChunk> merged, ChunkKeywordHit hit, double score) {
        if (hit == null || hit.getId() == null) {
            return;
        }
        RetrievedChunk existing = merged.get(hit.getId());
        if (existing == null) {
            merged.put(hit.getId(), RetrievedChunk.builder()
                    .chunkId(hit.getId())
                    .docId(hit.getDocId())
                    .kbId(hit.getKbId())
                    .chunkIndex(hit.getChunkIndex() == null ? 0 : hit.getChunkIndex())
                    .fileName(hit.getFileName())
                    .content(hit.getContent())
                    .keywordScore(score)
                    .hitSource("KEYWORD")
                    .build());
        } else {
            existing.setKeywordScore(Math.max(existing.getKeywordScore(), score));
        }
    }

    private Long parseLong(Object val) {
        if (val == null) {
            return null;
        }
        if (val instanceof Number n) {
            return n.longValue();
        }
        try {
            return Long.parseLong(String.valueOf(val).trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private Integer parseInt(Object val) {
        if (val == null) {
            return null;
        }
        if (val instanceof Number n) {
            return n.intValue();
        }
        try {
            return (int) Double.parseDouble(String.valueOf(val).trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
