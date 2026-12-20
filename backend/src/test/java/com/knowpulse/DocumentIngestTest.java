package com.knowpulse;

import com.knowpulse.rag.ingest.DocumentParser;
import com.knowpulse.rag.ingest.TextChunker;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DocumentIngestTest {

    private final TextChunker chunker = new TextChunker(500, 80);
    private final DocumentParser parser = new DocumentParser();

    @Test
    void chunkerHandlesBlankAndShortText() {
        assertTrue(chunker.split("   \n\n  ").isEmpty());
        List<String> single = chunker.split("这是一段很短的测试文本。");
        assertEquals(1, single.size());
        assertEquals("这是一段很短的测试文本。", single.get(0));
    }

    @Test
    void chunkerSplitsLongChineseParagraphWithOverlap() {
        String sentence = "企业知识库系统支持多格式文档异步解析与向量化存储。";
        String longText = sentence.repeat(30); // ~750 chars
        List<String> chunks = chunker.split(longText, 220, 40);

        assertTrue(chunks.size() >= 3);
        for (String c : chunks) {
            assertFalse(c.isBlank());
            assertTrue(c.length() <= 220);
        }
    }

    @Test
    void chunkerMergesMultipleParagraphsCleanly() {
        String text = "第一段内容介绍。\n\n第二段内容补充。\n\n" + "第三段较长内容。".repeat(20);
        List<String> chunks = chunker.split(text, 120, 20);
        assertTrue(chunks.size() >= 2);
        assertTrue(chunks.get(0).contains("第一段"));
    }

    @Test
    void chunkerSplitsByMarkdownSectionsWithoutOrphanHeadings() {
        String doc = """
                # 智汇科技员工手册

                ## 一、工作时间与考勤
                标准工作时间为 09:00 - 18:00，支持 30 分钟弹性打卡。

                ## 二、假期与请假流程
                入职满 1 年享有 5 天带薪年假，病假需提交医院证明。

                ## 三、差旅报销标准
                一线城市住宿上限 550 元/晚，餐补 120 元/天。
                """;
        List<String> chunks = chunker.split(doc, 600, 80);
        assertEquals(3, chunks.size());
        assertTrue(chunks.get(0).contains("# 智汇科技员工手册"));
        assertTrue(chunks.get(0).contains("## 一、工作时间与考勤"));
        assertFalse(chunks.get(0).contains("## 二、假期与请假流程"));
        assertTrue(chunks.get(1).startsWith("## 二、假期与请假流程"));
        assertTrue(chunks.get(2).startsWith("## 三、差旅报销标准"));
    }

    @Test
    void chunkerInjectsParentHeadingIntoOversizedSectionSubChunks() {
        String doc = "## 三、线上 FullGC 排查步骤\n\n"
                + "请先执行 jstat -gcutil 观察老年代变化趋势并保留现场快照。".repeat(18);
        List<String> chunks = chunker.split(doc, 220, 40);
        assertTrue(chunks.size() >= 3);
        for (String c : chunks) {
            assertTrue(c.startsWith("## 三、线上 FullGC 排查步骤"));
            assertTrue(c.length() <= 220);
        }
    }

    @Test
    void parserHandlesTxtAndMarkdownWithBom() {
        byte[] mdBytes = "\uFEFF# 标题\n\n正文内容".getBytes(StandardCharsets.UTF_8);
        String parsed = parser.parse(mdBytes, "md");
        assertFalse(parsed.startsWith("\uFEFF"));
        assertTrue(parsed.contains("# 标题"));

        String txt = parser.parse("Hello KnowPulse".getBytes(StandardCharsets.UTF_8), "txt");
        assertEquals("Hello KnowPulse", txt);
    }

    @Test
    void parserHandlesDocxParagraphAndTable() throws Exception {
        byte[] bytes;
        try (XWPFDocument doc = new XWPFDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            XWPFParagraph p = doc.createParagraph();
            p.createRun().setText("差旅报销规范说明");
            XWPFTable table = doc.createTable(1, 2);
            XWPFTableRow row = table.getRow(0);
            row.getCell(0).setText("一线城市");
            row.getCell(1).setText("550元");
            doc.write(out);
            bytes = out.toByteArray();
        }
        String parsed = parser.parse(bytes, "docx");
        assertTrue(parsed.contains("差旅报销规范说明"));
        assertTrue(parsed.contains("一线城市 | 550元"));
    }

    @Test
    void parserHandlesPdfText() throws Exception {
        byte[] bytes;
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.beginText();
                cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                cs.newLineAtOffset(50, 700);
                cs.showText("KnowPulse PDF Ingestion Test");
                cs.endText();
            }
            doc.save(out);
            bytes = out.toByteArray();
        }
        String parsed = parser.parse(bytes, "pdf");
        assertTrue(parsed.contains("KnowPulse PDF Ingestion Test"));
    }

    @Test
    void chunkerAggregatesMultiLevelMarkdownAndStripsHorizontalRules() {
        String doc = """
                # 办公安全与用印管理规定

                > 制度编号：KP-ADM-2026-02

                ---

                ## 一、办公场所安全

                ### 1.1 门禁管理
                员工须刷本人实名工卡进入办公区，严禁尾随他人进入。

                ### 1.2 离屏锁屏
                离开工位超过三分钟必须锁定屏幕，纸质涉密资料及时收回。

                ---

                ## 二、会议室预订规则

                ### 2.1 超时释放
                会议开始后十五分钟未签到，系统将自动释放该会议室供其他同事即时预订，连续三次爽约将限制优先预订权限。
                """;
        List<String> chunks = chunker.split(doc, 600, 80);
        assertEquals(2, chunks.size());
        for (String c : chunks) {
            assertFalse(c.contains("---"));
            assertTrue(c.length() >= 60);
        }
        assertTrue(chunks.get(0).contains("# 办公安全与用印管理规定"));
        assertTrue(chunks.get(0).contains("### 1.1 门禁管理"));
        assertTrue(chunks.get(0).contains("### 1.2 离屏锁屏"));
        assertTrue(chunks.get(1).startsWith("## 二、会议室预订规则"));
        assertTrue(chunks.get(1).contains("### 2.1 超时释放"));
    }

    @Test
    void parserOutputsMarkdownTableForMultiRowDocxTable() throws Exception {
        byte[] bytes;
        try (XWPFDocument doc = new XWPFDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            XWPFTable table = doc.createTable(2, 2);
            table.getRow(0).getCell(0).setText("等级");
            table.getRow(0).getCell(1).setText("比例");
            table.getRow(1).getCell(0).setText("S");
            table.getRow(1).getCell(1).setText("10%");
            doc.write(out);
            bytes = out.toByteArray();
        }
        String parsed = parser.parse(bytes, "docx");
        assertTrue(parsed.contains("| 等级 | 比例 |"));
        assertTrue(parsed.contains("| --- | --- |"));
        assertTrue(parsed.contains("| S | 10% |"));
    }
}
