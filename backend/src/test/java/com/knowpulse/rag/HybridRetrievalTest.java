package com.knowpulse.rag;

import com.knowpulse.entity.ChatMessage;
import com.knowpulse.rag.retrieve.RagPromptBuilder;
import com.knowpulse.rag.retrieve.RetrievedChunk;
import com.knowpulse.rag.retrieve.RrfFusion;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.prompt.Prompt;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HybridRetrievalTest {

    @Test
    void testCleanQueryRemovesStopWordsAndPunctuation() {
        String cleaned = RrfFusion.cleanQueryForKeyword("请问一下，差旅一线城市住宿报销上限是多少？");
        assertTrue(cleaned.contains("差旅一线城市住宿报销上限"));
        assertFalse(cleaned.contains("请问"));
        assertFalse(cleaned.contains("多少"));
    }

    @Test
    void testExtractExactTechnicalTokens() {
        List<String> tokens = RrfFusion.extractExactTokens("线上出现 502 Bad Gateway 和 FullGC 告警怎么用 jstat 排查？");
        assertTrue(tokens.contains("502"));
        assertTrue(tokens.contains("FullGC"));
        assertTrue(tokens.contains("jstat"));
    }

    @Test
    void testRrfFusionBoostsHybridHitAndDeduplicates() {
        RetrievedChunk v1 = RetrievedChunk.builder().chunkId(1L).docId(1L).fileName("A.md").vectorScore(0.85).build();
        RetrievedChunk v2 = RetrievedChunk.builder().chunkId(2L).docId(1L).fileName("A.md").vectorScore(0.75).build();
        RetrievedChunk k1 = RetrievedChunk.builder().chunkId(3L).docId(2L).fileName("B.md").keywordScore(3.2).build();
        RetrievedChunk k2 = RetrievedChunk.builder().chunkId(2L).docId(1L).fileName("A.md").keywordScore(2.8).build();

        List<RetrievedChunk> fused = RrfFusion.fuse(List.of(v1, v2), List.of(k1, k2), 60, 3);
        assertEquals(3, fused.size());
        // chunkId=2 同时命中两路，RRF 分数最高：1/62 + 1/62 = 2/62 > 1/61
        assertEquals(2L, fused.get(0).getChunkId());
        assertEquals("HYBRID", fused.get(0).getHitSource());
        assertEquals(0.75, fused.get(0).getVectorScore(), 0.0001);
        assertEquals(2.8, fused.get(0).getKeywordScore(), 0.0001);
    }

    @Test
    void testRrfFusionMarksSingleChannelSources() {
        RetrievedChunk v1 = RetrievedChunk.builder().chunkId(10L).docId(1L).vectorScore(0.66).build();
        RetrievedChunk k1 = RetrievedChunk.builder().chunkId(20L).docId(2L).keywordScore(1.5).build();

        List<RetrievedChunk> fused = RrfFusion.fuse(List.of(v1), List.of(k1), 60, 4);
        assertEquals(2, fused.size());
        assertEquals("VECTOR", fused.get(0).getHitSource());
        assertEquals("KEYWORD", fused.get(1).getHitSource());
    }

    @Test
    void testPromptBuilderWithNoContextUsesAntiHallucinationRule() {
        String sys = RagPromptBuilder.buildSystemPrompt(List.of());
        assertTrue(sys.contains("未检索到任何相关文档片段"));
        assertTrue(sys.contains("严禁"));
        assertTrue(sys.contains("不要输出虚假的 [1]、[2]"));
    }

    @Test
    void testPromptBuilderWithContextAndHistoryTruncation() {
        RetrievedChunk chunk = RetrievedChunk.builder()
                .chunkId(1L)
                .docId(1L)
                .chunkIndex(2)
                .fileName("员工手册与报销制度.md")
                .content("一线城市住宿上限 600 元/晚。")
                .build();

        ChatMessage u1 = new ChatMessage();
        u1.setRole("USER");
        u1.setContent("差旅标准是什么？");
        ChatMessage a1 = new ChatMessage();
        a1.setRole("ASSISTANT");
        a1.setContent("长".repeat(1200));

        Prompt prompt = RagPromptBuilder.buildPrompt(List.of(chunk), List.of(u1, a1), "一线城市呢？", 6);
        assertEquals(4, prompt.getInstructions().size());
        assertTrue(prompt.getInstructions().get(0).getText().contains("[1] 来源文档：员工手册与报销制度.md（Chunk #2）"));
        assertTrue(prompt.getInstructions().get(2).getText().length() <= RagPromptBuilder.MAX_HISTORY_ASSISTANT_CHARS + 3);
        assertEquals("一线城市呢？", prompt.getInstructions().get(3).getText());
    }
}
