package com.knowpulse.rag.retrieve;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * RRF（Reciprocal Rank Fusion）倒数排名融合与关键词预处理工具。
 */
public final class RrfFusion {

    private static final Pattern PUNCTUATION_PATTERN = Pattern.compile("[\\p{P}\\p{S}\\s]+");
    private static final Pattern EXACT_TOKEN_PATTERN = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]{1,31}");

    // 常见中文对话停用词/疑问词（长度降序排列以避免子串残缺）
    private static final List<String> STOP_PHRASES = List.of(
            "请问一下", "能不能", "是不是", "有什么", "为什么", "有哪些", "怎么样",
            "告诉我", "帮我查", "请说明", "怎么", "如何", "什么", "哪些", "多少",
            "请问", "一下", "我们", "你们", "他们", "公司", "项目", "可以", "需要",
            "应该", "是否", "里面", "关于", "时候", "哪里", "哪个", "几个",
            "吗", "呢", "啊", "吧", "呀", "的", "了", "是", "在", "有", "我", "你", "和", "与", "或", "及", "对", "给", "把", "被"
    );

    private RrfFusion() {
    }

    /**
     * 清洗对话式提问，去掉标点与高频中文停用词，避免 MySQL ngram 全文检索因“怎么/多少”等词误召回。
     */
    public static String cleanQueryForKeyword(String rawQuery) {
        if (rawQuery == null || rawQuery.isBlank()) {
            return "";
        }
        String cleaned = rawQuery;
        for (String phrase : STOP_PHRASES) {
            cleaned = cleaned.replace(phrase, " ");
        }
        cleaned = PUNCTUATION_PATTERN.matcher(cleaned).replaceAll(" ").trim();
        // 去重保留顺序的短语拼接
        String[] parts = cleaned.split("\\s+");
        Set<String> unique = new LinkedHashSet<>();
        for (String part : parts) {
            if (part.length() >= 2) {
                unique.add(part);
            }
        }
        return String.join(" ", unique).trim();
    }

    /**
     * 提取英文/数字技术关键词（如 502、FullGC、jstat、OOM、JWT、MinIO、Redis），用于 LIKE 精确召回兜底。
     */
    public static List<String> extractExactTokens(String rawQuery) {
        if (rawQuery == null || rawQuery.isBlank()) {
            return List.of();
        }
        Matcher matcher = EXACT_TOKEN_PATTERN.matcher(rawQuery);
        Set<String> tokens = new LinkedHashSet<>();
        while (matcher.find()) {
            String token = matcher.group();
            // 跳过纯常见无意义英文停用词
            String lower = token.toLowerCase(Locale.ROOT);
            if (lower.equals("is") || lower.equals("to") || lower.equals("in")
                    || lower.equals("of") || lower.equals("the") || lower.equals("and")) {
                continue;
            }
            tokens.add(token);
        }
        return new ArrayList<>(tokens);
    }

    /**
     * 使用 Reciprocal Rank Fusion 合并向量检索与关键词检索结果并按 rrfScore 降序截断。
     * 公式：RRF(c) = sum(1 / (rrfK + rank))，rank 从 1 开始。
     */
    public static List<RetrievedChunk> fuse(List<RetrievedChunk> vectorHits,
                                            List<RetrievedChunk> keywordHits,
                                            int rrfK,
                                            int finalTopK) {
        int safeK = Math.max(1, rrfK);
        Map<Long, RetrievedChunk> merged = new LinkedHashMap<>();
        Map<Long, Boolean> inVector = new LinkedHashMap<>();
        Map<Long, Boolean> inKeyword = new LinkedHashMap<>();

        if (vectorHits != null) {
            for (int i = 0; i < vectorHits.size(); i++) {
                RetrievedChunk hit = vectorHits.get(i);
                if (hit == null || hit.getChunkId() == null) {
                    continue;
                }
                if (Boolean.TRUE.equals(inVector.get(hit.getChunkId()))) {
                    continue;
                }
                inVector.put(hit.getChunkId(), true);
                double contribution = 1.0 / (safeK + i + 1);
                RetrievedChunk existing = merged.get(hit.getChunkId());
                if (existing == null) {
                    existing = copyChunk(hit);
                    existing.setRrfScore(contribution);
                    merged.put(hit.getChunkId(), existing);
                } else {
                    existing.setVectorScore(Math.max(existing.getVectorScore(), hit.getVectorScore()));
                    existing.setRrfScore(existing.getRrfScore() + contribution);
                }
            }
        }

        if (keywordHits != null) {
            for (int i = 0; i < keywordHits.size(); i++) {
                RetrievedChunk hit = keywordHits.get(i);
                if (hit == null || hit.getChunkId() == null) {
                    continue;
                }
                if (Boolean.TRUE.equals(inKeyword.get(hit.getChunkId()))) {
                    continue;
                }
                inKeyword.put(hit.getChunkId(), true);
                double contribution = 1.0 / (safeK + i + 1);
                RetrievedChunk existing = merged.get(hit.getChunkId());
                if (existing == null) {
                    existing = copyChunk(hit);
                    existing.setRrfScore(contribution);
                    merged.put(hit.getChunkId(), existing);
                } else {
                    existing.setKeywordScore(Math.max(existing.getKeywordScore(), hit.getKeywordScore()));
                    existing.setRrfScore(existing.getRrfScore() + contribution);
                }
            }
        }

        for (Map.Entry<Long, RetrievedChunk> entry : merged.entrySet()) {
            Long id = entry.getKey();
            boolean v = Boolean.TRUE.equals(inVector.get(id));
            boolean k = Boolean.TRUE.equals(inKeyword.get(id));
            if (v && k) {
                entry.getValue().setHitSource("HYBRID");
            } else if (v) {
                entry.getValue().setHitSource("VECTOR");
            } else {
                entry.getValue().setHitSource("KEYWORD");
            }
        }

        List<RetrievedChunk> ranked = new ArrayList<>(merged.values());
        ranked.sort(Comparator.comparingDouble(RetrievedChunk::getRrfScore).reversed()
                .thenComparing(Comparator.comparingDouble(RetrievedChunk::getVectorScore).reversed())
                .thenComparing(Comparator.comparingDouble(RetrievedChunk::getKeywordScore).reversed()));

        if (finalTopK > 0 && ranked.size() > finalTopK) {
            return new ArrayList<>(ranked.subList(0, finalTopK));
        }
        return ranked;
    }

    private static RetrievedChunk copyChunk(RetrievedChunk src) {
        return RetrievedChunk.builder()
                .chunkId(src.getChunkId())
                .docId(src.getDocId())
                .kbId(src.getKbId())
                .chunkIndex(src.getChunkIndex())
                .fileName(src.getFileName())
                .content(src.getContent())
                .vectorScore(src.getVectorScore())
                .keywordScore(src.getKeywordScore())
                .rrfScore(src.getRrfScore())
                .hitSource(src.getHitSource())
                .build();
    }
}
