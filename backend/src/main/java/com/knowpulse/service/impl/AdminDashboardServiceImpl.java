package com.knowpulse.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.knowpulse.dto.CitationVO;
import com.knowpulse.dto.DashboardOverviewVO;
import com.knowpulse.dto.DashboardRankingsVO;
import com.knowpulse.dto.DashboardTrendItemVO;
import com.knowpulse.dto.KbDistributionItemVO;
import com.knowpulse.entity.ChatFeedback;
import com.knowpulse.entity.ChatMessage;
import com.knowpulse.entity.KbBase;
import com.knowpulse.entity.KbDocument;
import com.knowpulse.mapper.ApiUsageLogMapper;
import com.knowpulse.mapper.ChatFeedbackMapper;
import com.knowpulse.mapper.ChatMessageMapper;
import com.knowpulse.mapper.KbBaseMapper;
import com.knowpulse.mapper.KbDocChunkMapper;
import com.knowpulse.mapper.KbDocumentMapper;
import com.knowpulse.mapper.SysUserMapper;
import com.knowpulse.rag.governance.HotQaCacheService;
import com.knowpulse.service.AdminDashboardService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class AdminDashboardServiceImpl implements AdminDashboardService {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter LABEL_FMT = DateTimeFormatter.ofPattern("MM-dd");

    private final KbBaseMapper kbBaseMapper;
    private final KbDocumentMapper kbDocumentMapper;
    private final KbDocChunkMapper kbDocChunkMapper;
    private final SysUserMapper sysUserMapper;
    private final ChatFeedbackMapper chatFeedbackMapper;
    private final ApiUsageLogMapper apiUsageLogMapper;
    private final ChatMessageMapper chatMessageMapper;
    private final ObjectMapper objectMapper;

    @Override
    public DashboardOverviewVO getOverview() {
        long totalKbs = nonNull(kbBaseMapper.selectCount(null));
        long totalDocs = nonNull(kbDocumentMapper.selectCount(null));
        long completedDocs = nonNull(kbDocumentMapper.selectCount(
                new LambdaQueryWrapper<KbDocument>().eq(KbDocument::getParseStatus, "COMPLETED")));
        long totalChunks = nonNull(kbDocChunkMapper.selectCount(null));
        long totalUsers = nonNull(sysUserMapper.selectCount(null));

        LocalDateTime todayStart = LocalDate.now().atStartOfDay();
        ApiUsageLogMapper.UsageSummaryRow usage = apiUsageLogMapper.selectUsageSummary(todayStart);

        long totalCalls = usage == null ? 0L : nonNull(usage.getTotalCalls());
        long todayCalls = usage == null ? 0L : nonNull(usage.getTodayCalls());
        long successCalls = usage == null ? 0L : nonNull(usage.getSuccessCalls());
        long cacheHitCalls = usage == null ? 0L : nonNull(usage.getCacheHitCalls());
        long totalTokens = usage == null ? 0L : nonNull(usage.getTotalTokens());
        long promptTokens = usage == null ? 0L : nonNull(usage.getPromptTokens());
        long completionTokens = usage == null ? 0L : nonNull(usage.getCompletionTokens());
        int avgLatencyMs = (usage == null || usage.getAvgLatencyMs() == null) ? 0 : usage.getAvgLatencyMs();

        long totalFeedback = nonNull(chatFeedbackMapper.selectCount(null));
        long positiveFeedback = nonNull(chatFeedbackMapper.selectCount(
                new LambdaQueryWrapper<ChatFeedback>().eq(ChatFeedback::getRating, 1)));
        long negativeFeedback = nonNull(chatFeedbackMapper.selectCount(
                new LambdaQueryWrapper<ChatFeedback>().eq(ChatFeedback::getRating, -1)));
        long pendingFeedback = nonNull(chatFeedbackMapper.selectCount(
                new LambdaQueryWrapper<ChatFeedback>()
                        .eq(ChatFeedback::getRating, -1)
                        .eq(ChatFeedback::getStatus, 0)));

        return DashboardOverviewVO.builder()
                .totalKbs(totalKbs)
                .totalDocs(totalDocs)
                .completedDocs(completedDocs)
                .totalChunks(totalChunks)
                .totalUsers(totalUsers)
                .totalCalls(totalCalls)
                .todayCalls(todayCalls)
                .successCalls(successCalls)
                .cacheHitCalls(cacheHitCalls)
                .cacheHitRate(percent(cacheHitCalls, totalCalls))
                .successRate(percent(successCalls, totalCalls))
                .totalTokens(totalTokens)
                .promptTokens(promptTokens)
                .completionTokens(completionTokens)
                .avgLatencyMs(avgLatencyMs)
                .totalFeedback(totalFeedback)
                .positiveFeedback(positiveFeedback)
                .negativeFeedback(negativeFeedback)
                .pendingFeedback(pendingFeedback)
                .satisfactionRate(percent(positiveFeedback, totalFeedback))
                .build();
    }

    @Override
    public List<DashboardTrendItemVO> getTrends(int days) {
        int safeDays = Math.max(1, Math.min(30, days));
        LocalDate today = LocalDate.now();
        LocalDate startDate = today.minusDays(safeDays - 1L);

        List<ApiUsageLogMapper.DailyUsageRow> rows = apiUsageLogMapper.selectDailyTrends(startDate.atStartOfDay());
        Map<String, ApiUsageLogMapper.DailyUsageRow> byDate = new HashMap<>();
        if (rows != null) {
            for (ApiUsageLogMapper.DailyUsageRow row : rows) {
                if (row != null && row.getStatDate() != null) {
                    byDate.put(row.getStatDate(), row);
                }
            }
        }

        List<DashboardTrendItemVO> result = new ArrayList<>(safeDays);
        for (int i = 0; i < safeDays; i++) {
            LocalDate d = startDate.plusDays(i);
            String dateKey = d.format(DATE_FMT);
            ApiUsageLogMapper.DailyUsageRow row = byDate.get(dateKey);
            result.add(DashboardTrendItemVO.builder()
                    .date(dateKey)
                    .label(d.format(LABEL_FMT))
                    .totalCalls(row == null ? 0L : nonNull(row.getTotalCalls()))
                    .cacheHitCalls(row == null ? 0L : nonNull(row.getCacheHitCalls()))
                    .totalTokens(row == null ? 0L : nonNull(row.getTotalTokens()))
                    .avgLatencyMs((row == null || row.getAvgLatencyMs() == null) ? 0 : row.getAvgLatencyMs())
                    .build());
        }
        return result;
    }

    @Override
    public List<KbDistributionItemVO> getKbDistribution() {
        List<KbBase> list = kbBaseMapper.selectList(
                new LambdaQueryWrapper<KbBase>()
                        .orderByDesc(KbBase::getChunkCount)
                        .orderByAsc(KbBase::getId));
        return list.stream()
                .map(kb -> KbDistributionItemVO.builder()
                        .kbId(kb.getId())
                        .kbName(kb.getName())
                        .docCount(kb.getDocCount() == null ? 0 : kb.getDocCount())
                        .chunkCount(kb.getChunkCount() == null ? 0 : kb.getChunkCount())
                        .build())
                .toList();
    }

    @Override
    public DashboardRankingsVO getRankings(int limit) {
        int safeLimit = Math.max(1, Math.min(20, limit));
        return DashboardRankingsVO.builder()
                .topQuestions(buildTopQuestions(safeLimit))
                .topCitedDocs(buildTopCitedDocs(safeLimit))
                .build();
    }

    private List<DashboardRankingsVO.QuestionRankItem> buildTopQuestions(int safeLimit) {
        List<ChatMessage> userMessages = chatMessageMapper.selectList(
                new LambdaQueryWrapper<ChatMessage>()
                        .select(ChatMessage::getContent, ChatMessage::getCreatedAt)
                        .eq(ChatMessage::getRole, "USER")
                        .orderByDesc(ChatMessage::getCreatedAt)
                        .last("LIMIT 2000"));
        if (userMessages == null || userMessages.isEmpty()) {
            return List.of();
        }

        Map<String, QuestionAccumulator> stats = new LinkedHashMap<>();
        for (ChatMessage msg : userMessages) {
            if (msg == null || msg.getContent() == null || msg.getContent().isBlank()) {
                continue;
            }
            String normalized = HotQaCacheService.normalizeQuestion(msg.getContent());
            if (normalized.isEmpty()) {
                continue;
            }
            String rawTrimmed = msg.getContent().trim().replaceAll("\\s+", " ");
            String display = rawTrimmed.length() > 120 ? rawTrimmed.substring(0, 120) + "..." : rawTrimmed;
            LocalDateTime createdAt = msg.getCreatedAt();

            QuestionAccumulator acc = stats.get(normalized);
            if (acc == null) {
                stats.put(normalized, new QuestionAccumulator(display, 1L, createdAt));
            } else {
                acc.count++;
                if (createdAt != null && (acc.lastAskedAt == null || createdAt.isAfter(acc.lastAskedAt))) {
                    acc.lastAskedAt = createdAt;
                    acc.displayQuestion = display;
                }
            }
        }

        return stats.values().stream()
                .sorted(Comparator
                        .comparingLong((QuestionAccumulator a) -> a.count).reversed()
                        .thenComparing(a -> a.lastAskedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(safeLimit)
                .map(a -> DashboardRankingsVO.QuestionRankItem.builder()
                        .question(a.displayQuestion)
                        .askCount(a.count)
                        .lastAskedAt(a.lastAskedAt)
                        .build())
                .toList();
    }

    private List<DashboardRankingsVO.DocRankItem> buildTopCitedDocs(int safeLimit) {
        List<ChatMessage> assistantMessages = chatMessageMapper.selectList(
                new LambdaQueryWrapper<ChatMessage>()
                        .select(ChatMessage::getCitationsJson)
                        .eq(ChatMessage::getRole, "ASSISTANT")
                        .isNotNull(ChatMessage::getCitationsJson)
                        .ne(ChatMessage::getCitationsJson, "")
                        .orderByDesc(ChatMessage::getCreatedAt)
                        .last("LIMIT 2000"));
        if (assistantMessages == null || assistantMessages.isEmpty()) {
            return List.of();
        }

        Map<Long, String> kbNameMap = new HashMap<>();
        List<KbBase> kbs = kbBaseMapper.selectList(null);
        if (kbs != null) {
            for (KbBase kb : kbs) {
                if (kb != null && kb.getId() != null) {
                    kbNameMap.put(kb.getId(), kb.getName() == null ? "" : kb.getName());
                }
            }
        }

        Map<String, DocAccumulator> stats = new LinkedHashMap<>();
        for (ChatMessage msg : assistantMessages) {
            if (msg == null || msg.getCitationsJson() == null || msg.getCitationsJson().isBlank()) {
                continue;
            }
            List<CitationVO> citations;
            try {
                citations = objectMapper.readValue(msg.getCitationsJson(), new TypeReference<List<CitationVO>>() {});
            } catch (Exception e) {
                log.debug("跳过无法解析的 citations_json: {}", e.getMessage());
                continue;
            }
            if (citations == null || citations.isEmpty()) {
                continue;
            }

            Set<String> seenInMessage = new HashSet<>();
            for (CitationVO c : citations) {
                if (c == null) {
                    continue;
                }
                Long docId = c.getDocId();
                String fileName = c.getFileName() == null ? "" : c.getFileName().trim();
                if (docId == null && fileName.isEmpty()) {
                    continue;
                }
                String key = docId != null ? "id:" + docId : "name:" + fileName;
                if (!seenInMessage.add(key)) {
                    continue;
                }
                Long kbId = c.getKbId();
                String kbName = kbId != null ? kbNameMap.getOrDefault(kbId, "") : "";
                DocAccumulator acc = stats.get(key);
                if (acc == null) {
                    stats.put(key, new DocAccumulator(docId, fileName.isEmpty() ? ("文档#" + docId) : fileName, kbId, kbName, 1L));
                } else {
                    acc.count++;
                }
            }
        }

        return stats.values().stream()
                .sorted(Comparator
                        .comparingLong((DocAccumulator a) -> a.count).reversed()
                        .thenComparing(a -> a.docId, Comparator.nullsLast(Comparator.naturalOrder())))
                .limit(safeLimit)
                .map(a -> DashboardRankingsVO.DocRankItem.builder()
                        .docId(a.docId)
                        .fileName(a.fileName)
                        .kbId(a.kbId)
                        .kbName(a.kbName)
                        .citeCount(a.count)
                        .build())
                .toList();
    }

    private static final class QuestionAccumulator {
        private String displayQuestion;
        private long count;
        private LocalDateTime lastAskedAt;

        private QuestionAccumulator(String displayQuestion, long count, LocalDateTime lastAskedAt) {
            this.displayQuestion = displayQuestion;
            this.count = count;
            this.lastAskedAt = lastAskedAt;
        }
    }

    private static final class DocAccumulator {
        private final Long docId;
        private final String fileName;
        private final Long kbId;
        private final String kbName;
        private long count;

        private DocAccumulator(Long docId, String fileName, Long kbId, String kbName, long count) {
            this.docId = docId;
            this.fileName = fileName;
            this.kbId = kbId;
            this.kbName = kbName;
            this.count = count;
        }
    }

    private static long nonNull(Long value) {
        return value == null ? 0L : value;
    }

    static double percent(long numerator, long denominator) {
        if (denominator <= 0L) {
            return 0.0;
        }
        return Math.round((numerator * 1000.0) / denominator) / 10.0;
    }
}
