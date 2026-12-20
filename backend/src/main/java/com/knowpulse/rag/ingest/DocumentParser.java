package com.knowpulse.rag.ingest;

import com.knowpulse.common.BusinessException;
import com.knowpulse.common.ErrorCode;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xwpf.usermodel.IBodyElement;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableCell;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

@Component
public class DocumentParser {

    private static final Pattern CN_HEADING_PATTERN = Pattern.compile(
            "^(?:第[一二三四五六七八九十百0-9]+[章节篇]\\s*\\S.*|[一二三四五六七八九十]+[、.．]\\s*\\S.*)$"
    );
    private static final Pattern LIST_ITEM_START_PATTERN = Pattern.compile(
            "^(?:\\d+[.、)）]\\s*\\S.*|[-•*]\\s+\\S.*)$"
    );

    public String parse(byte[] bytes, String fileType) {
        if (bytes == null || bytes.length == 0) {
            return "";
        }
        String normalizedType = fileType == null ? "" : fileType.toLowerCase(Locale.ROOT).trim();
        try {
            return switch (normalizedType) {
                case "pdf" -> parsePdf(bytes);
                case "docx" -> parseDocx(bytes);
                case "md", "txt" -> parseText(bytes);
                default -> throw new BusinessException(ErrorCode.UNSUPPORTED_FILE_TYPE);
            };
        } catch (BusinessException ex) {
            throw ex;
        } catch (IOException ex) {
            throw new BusinessException(500, "文档解析失败: " + ex.getMessage());
        }
    }

    private String parsePdf(byte[] bytes) throws IOException {
        try (PDDocument document = Loader.loadPDF(bytes)) {
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            return normalizePdfText(stripper.getText(document));
        }
    }

    /**
     * 清理 PDF 提取文本中的视觉软换行，保留章节标题、列表条目与自然段落边界。
     */
    private String normalizePdfText(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String[] lines = raw.replace("\r\n", "\n").replace("\r", "\n").split("\n", -1);
        List<String> paragraphs = new ArrayList<>();
        StringBuilder current = new StringBuilder();

        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) {
                flushParagraph(paragraphs, current);
                continue;
            }

            boolean isHeading = CN_HEADING_PATTERN.matcher(trimmed).matches();
            boolean isListStart = LIST_ITEM_START_PATTERN.matcher(trimmed).matches();
            if (isHeading) {
                flushParagraph(paragraphs, current);
                paragraphs.add(trimmed);
                continue;
            }

            if (current.isEmpty()) {
                current.append(trimmed);
                continue;
            }

            String prev = current.toString();
            if (isListStart || endsWithParagraphBreak(prev) || isShortMetadataLine(prev)) {
                flushParagraph(paragraphs, current);
                current.append(trimmed);
            } else {
                appendWrappedLine(current, trimmed);
            }
        }
        flushParagraph(paragraphs, current);
        return String.join("\n\n", paragraphs);
    }

    private void flushParagraph(List<String> paragraphs, StringBuilder current) {
        if (!current.isEmpty()) {
            String text = current.toString().trim();
            if (!text.isEmpty()) {
                paragraphs.add(text);
            }
            current.setLength(0);
        }
    }

    private boolean endsWithParagraphBreak(String prev) {
        char last = prev.charAt(prev.length() - 1);
        return last == '。' || last == '！' || last == '？' || last == '；' || last == '：' || last == ':';
    }

    private boolean isShortMetadataLine(String prev) {
        return prev.length() <= 35 && (prev.contains("·") || prev.contains("|"));
    }

    private void appendWrappedLine(StringBuilder current, String nextLine) {
        char lastChar = current.charAt(current.length() - 1);
        char firstChar = nextLine.charAt(0);
        if (isAsciiWordChar(lastChar) && isAsciiWordChar(firstChar)) {
            current.append(' ');
        }
        current.append(nextLine);
    }

    private boolean isAsciiWordChar(char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z');
    }

    private String parseDocx(byte[] bytes) throws IOException {
        StringBuilder sb = new StringBuilder();
        try (XWPFDocument document = new XWPFDocument(new ByteArrayInputStream(bytes))) {
            for (IBodyElement element : document.getBodyElements()) {
                if (element instanceof XWPFParagraph paragraph) {
                    String text = paragraph.getText();
                    if (text != null && !text.isBlank()) {
                        sb.append(text.trim()).append("\n\n");
                    }
                } else if (element instanceof XWPFTable table) {
                    List<List<String>> rowsData = new ArrayList<>();
                    for (XWPFTableRow row : table.getRows()) {
                        List<String> cells = new ArrayList<>();
                        boolean rowHasText = false;
                        for (XWPFTableCell cell : row.getTableCells()) {
                            String cellText = cell.getText();
                            String cleaned = cellText == null ? "" : cellText.replaceAll("\\s+", " ").trim();
                            if (!cleaned.isEmpty()) {
                                rowHasText = true;
                            }
                            cells.add(cleaned);
                        }
                        if (rowHasText) {
                            rowsData.add(cells);
                        }
                    }
                    if (!rowsData.isEmpty()) {
                        int cols = rowsData.get(0).size();
                        if (rowsData.size() >= 2 && cols >= 2) {
                            sb.append("| ").append(String.join(" | ", rowsData.get(0))).append(" |\n");
                            sb.append("|");
                            for (int c = 0; c < cols; c++) {
                                sb.append(" --- |");
                            }
                            sb.append("\n");
                            for (int r = 1; r < rowsData.size(); r++) {
                                sb.append("| ").append(String.join(" | ", rowsData.get(r))).append(" |\n");
                            }
                        } else {
                            for (List<String> row : rowsData) {
                                sb.append("| ").append(String.join(" | ", row)).append(" |\n");
                            }
                        }
                        sb.append("\n");
                    }
                }
            }
        }
        return sb.toString().trim();
    }

    private String parseText(byte[] bytes) {
        String text = new String(bytes, StandardCharsets.UTF_8);
        if (text.startsWith("\uFEFF")) {
            text = text.substring(1);
        }
        return text;
    }
}
