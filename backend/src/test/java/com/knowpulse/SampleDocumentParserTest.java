package com.knowpulse;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.knowpulse.rag.ingest.DocumentParser;
import com.knowpulse.rag.ingest.TextChunker;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SampleDocumentParserTest {

    private final DocumentParser documentParser = new DocumentParser();
    private final TextChunker textChunker = new TextChunker(600, 80);
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void shouldParseAndChunkAllSampleDocsAcrossFormats() throws Exception {
        Path docsDir = Files.isRegularFile(Paths.get("../docs/sample-docs/manifest.json"))
                ? Paths.get("../docs/sample-docs")
                : Paths.get("docs/sample-docs");
        Path manifestPath = docsDir.resolve("manifest.json");
        assertTrue(Files.isRegularFile(manifestPath), "manifest.json should exist");

        List<SampleDocEntry> entries = objectMapper.readValue(
                Files.readString(manifestPath),
                new TypeReference<>() {
                }
        );
        assertEquals(13, entries.size());

        Set<String> formats = new HashSet<>();
        Map<String, String> parsedByFile = new HashMap<>();

        for (SampleDocEntry entry : entries) {
            Path filePath = docsDir.resolve(entry.fileName());
            assertTrue(Files.isRegularFile(filePath), "Missing sample doc: " + entry.fileName());

            String ext = entry.fileName().substring(entry.fileName().lastIndexOf('.') + 1)
                    .toLowerCase(Locale.ROOT);
            formats.add(ext);

            byte[] bytes = Files.readAllBytes(filePath);
            if ("pdf".equals(ext)) {
                assertTrue(bytes.length < 1024 * 1024,
                        "PDF should be subsetted & compressed (< 1MB): " + entry.fileName() + " was " + bytes.length);
            }
            String parsedText = documentParser.parse(bytes, ext);
            assertFalse(parsedText.isBlank(), "Parsed text should not be blank: " + entry.fileName());
            assertTrue(parsedText.length() >= 2000, "Parsed text too short for " + entry.fileName() + ": " + parsedText.length());

            List<String> chunks = textChunker.split(parsedText);
            assertTrue(chunks.size() >= 5, "Expected >= 5 chunks for " + entry.fileName() + ", got " + chunks.size());

            for (int i = 0; i < chunks.size(); i++) {
                String chunk = chunks.get(i);
                assertTrue(chunk.length() >= 80,
                        String.format("Orphan/too-short chunk #%d (%d chars) in %s: %s",
                                i, chunk.length(), entry.fileName(), chunk));
                assertFalse(chunk.lines().anyMatch(line -> line.trim().equals("---")),
                        "Found residual '---' line in chunk #" + i + " of " + entry.fileName());
            }

            parsedByFile.put(entry.fileName(), parsedText);
        }

        assertEquals(Set.of("md", "txt", "docx", "pdf"), formats);

        String pdfText = parsedByFile.get("差旅与日常费用报销审核细则.pdf");
        assertTrue(pdfText.contains("报销") && pdfText.contains("发票"), "PDF text should retain Chinese content");
        assertTrue(pdfText.contains("028-88886666"), "PDF phone number should not be split across lines");
        assertTrue(pdfText.contains("每月 5 日（处理上月 16 日"), "PDF day '16' should not be split across lines");

        String hrDocx = parsedByFile.get("年度绩效考核与调薪晋升管理办法.docx");
        assertTrue(hrDocx.contains("绩效") && hrDocx.contains("晋升"), "HR DOCX should retain Chinese content and tables");
        assertTrue(hrDocx.contains("| --- |"), "HR DOCX should format tables as Markdown");

        String finDocx = parsedByFile.get("供应商采购付款与发票合规指南.docx");
        assertTrue(finDocx.contains("供应商") && finDocx.contains("比价"), "Finance DOCX should retain Chinese content and tables");
        assertTrue(finDocx.contains("| --- |"), "Finance DOCX should format tables as Markdown");

        String onboardingTxt = parsedByFile.get("新员工入职与IT设备领用指南.txt");
        assertTrue(onboardingTxt.contains("入职") && onboardingTxt.contains("回购"), "Onboarding TXT should retain Chinese content");

        String opsTxt = parsedByFile.get("系统巡检备份与应急预案.txt");
        assertTrue(opsTxt.contains("备份") && opsTxt.contains("应急"), "Ops TXT should retain Chinese content");

        String handbookMd = parsedByFile.get("员工手册与报销制度.md");
        assertTrue(handbookMd.contains("智汇云科技有限公司"), "Handbook should use unified company name");
    }

    private record SampleDocEntry(String kbName, String fileName) {
    }
}
