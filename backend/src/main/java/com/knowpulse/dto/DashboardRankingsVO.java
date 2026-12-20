package com.knowpulse.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DashboardRankingsVO {

    private List<QuestionRankItem> topQuestions;
    private List<DocRankItem> topCitedDocs;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class QuestionRankItem {
        private String question;
        private long askCount;
        private LocalDateTime lastAskedAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DocRankItem {
        private Long docId;
        private String fileName;
        private Long kbId;
        private String kbName;
        private long citeCount;
    }
}
