package com.knowpulse;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.knowpulse.dto.DashboardRankingsVO;
import com.knowpulse.entity.ChatMessage;
import com.knowpulse.entity.KbBase;
import com.knowpulse.mapper.ApiUsageLogMapper;
import com.knowpulse.mapper.ChatFeedbackMapper;
import com.knowpulse.mapper.ChatMessageMapper;
import com.knowpulse.mapper.KbBaseMapper;
import com.knowpulse.mapper.KbDocChunkMapper;
import com.knowpulse.mapper.KbDocumentMapper;
import com.knowpulse.mapper.SysUserMapper;
import com.knowpulse.service.impl.AdminDashboardServiceImpl;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class Batch4DashboardRankingsTest {

    private KbBaseMapper kbBaseMapper;
    private ChatMessageMapper chatMessageMapper;
    private AdminDashboardServiceImpl dashboardService;

    @BeforeAll
    static void initMybatisPlusLambdaCache() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), ChatMessage.class);
    }

    @BeforeEach
    void setUp() {
        kbBaseMapper = mock(KbBaseMapper.class);
        chatMessageMapper = mock(ChatMessageMapper.class);
        dashboardService = new AdminDashboardServiceImpl(
                kbBaseMapper,
                mock(KbDocumentMapper.class),
                mock(KbDocChunkMapper.class),
                mock(SysUserMapper.class),
                mock(ChatFeedbackMapper.class),
                mock(ApiUsageLogMapper.class),
                chatMessageMapper,
                new ObjectMapper()
        );
    }

    @Test
    void testTopQuestionsNormalizesAndSorts() {
        LocalDateTime now = LocalDateTime.now();
        List<ChatMessage> userMsgs = List.of(
                userMsg("入职第一年有多少天年假？", now.minusMinutes(10)),
                userMsg("  入职第一年有多少天年假 ", now.minusMinutes(5)),
                userMsg("入职第一年有多少天年假！", now.minusMinutes(1)),
                userMsg("FullGC 怎么排查？", now.minusMinutes(8)),
                userMsg("fullgc   怎么排查", now.minusMinutes(2)),
                userMsg("差旅住宿报销上限是多少", now.minusMinutes(3))
        );
        when(chatMessageMapper.selectList(any())).thenReturn(userMsgs, List.of());

        DashboardRankingsVO rankings = dashboardService.getRankings(2);
        assertEquals(2, rankings.getTopQuestions().size());
        assertEquals(3L, rankings.getTopQuestions().get(0).getAskCount());
        assertEquals("入职第一年有多少天年假！", rankings.getTopQuestions().get(0).getQuestion());
        assertEquals(2L, rankings.getTopQuestions().get(1).getAskCount());
    }

    @Test
    void testTopCitedDocsDeduplicatesPerMessageAndResolvesKbName() {
        KbBase kb1 = new KbBase();
        kb1.setId(1L);
        kb1.setName("员工手册与行政制度");
        KbBase kb3 = new KbBase();
        kb3.setId(3L);
        kb3.setName("研发部核心架构与安全规范");
        when(kbBaseMapper.selectList(null)).thenReturn(List.of(kb1, kb3));

        ChatMessage m1 = assistantMsg("[{\"docId\":1,\"kbId\":1,\"fileName\":\"员工手册.md\",\"chunkIndex\":0},"
                + "{\"docId\":1,\"kbId\":1,\"fileName\":\"员工手册.md\",\"chunkIndex\":1}]");
        ChatMessage m2 = assistantMsg("[{\"docId\":1,\"kbId\":1,\"fileName\":\"员工手册.md\",\"chunkIndex\":2},"
                + "{\"docId\":4,\"kbId\":3,\"fileName\":\"安全规范.md\",\"chunkIndex\":0}]");
        ChatMessage malformed = assistantMsg("{broken-json");

        when(chatMessageMapper.selectList(any())).thenReturn(List.of(), List.of(m1, m2, malformed));

        DashboardRankingsVO rankings = dashboardService.getRankings(10);
        assertEquals(2, rankings.getTopCitedDocs().size());
        assertEquals(1L, rankings.getTopCitedDocs().get(0).getDocId());
        assertEquals(2L, rankings.getTopCitedDocs().get(0).getCiteCount());
        assertEquals("员工手册与行政制度", rankings.getTopCitedDocs().get(0).getKbName());

        assertEquals(4L, rankings.getTopCitedDocs().get(1).getDocId());
        assertEquals(1L, rankings.getTopCitedDocs().get(1).getCiteCount());
        assertEquals("研发部核心架构与安全规范", rankings.getTopCitedDocs().get(1).getKbName());
    }

    @Test
    void testEmptyRankings() {
        when(chatMessageMapper.selectList(any())).thenReturn(List.of(), List.of());
        DashboardRankingsVO rankings = dashboardService.getRankings(10);
        assertTrue(rankings.getTopQuestions().isEmpty());
        assertTrue(rankings.getTopCitedDocs().isEmpty());
    }

    private static ChatMessage userMsg(String content, LocalDateTime createdAt) {
        ChatMessage m = new ChatMessage();
        m.setRole("USER");
        m.setContent(content);
        m.setCreatedAt(createdAt);
        return m;
    }

    private static ChatMessage assistantMsg(String citationsJson) {
        ChatMessage m = new ChatMessage();
        m.setRole("ASSISTANT");
        m.setCitationsJson(citationsJson);
        return m;
    }
}
