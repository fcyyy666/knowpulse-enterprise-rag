package com.knowpulse.rag.ingest;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

@Component
public class TextChunker {

    private static final Pattern MD_HEADING_PATTERN = Pattern.compile("^#{1,6}\\s+\\S.*$");
    private static final Pattern CN_CHAPTER_PATTERN = Pattern.compile(
            "^(?:第[一二三四五六七八九十百0-9]+[章节篇]\\s*\\S.*|[一二三四五六七八九十]+[、.．]\\s*\\S.*)$"
    );

    private final int defaultChunkSize;
    private final int defaultOverlap;

    public TextChunker(
            @Value("${knowpulse.rag.chunk-size:600}") int defaultChunkSize,
            @Value("${knowpulse.rag.chunk-overlap:80}") int defaultOverlap) {
        this.defaultChunkSize = defaultChunkSize;
        this.defaultOverlap = defaultOverlap;
    }

    public List<String> split(String rawText) {
        return split(rawText, defaultChunkSize, defaultOverlap);
    }

    public List<String> split(String rawText, int maxChars, int overlapChars) {
        List<String> result = new ArrayList<>();
        if (rawText == null || rawText.isBlank()) {
            return result;
        }
        int safeMax = Math.max(80, maxChars);
        int safeOverlap = Math.max(0, Math.min(overlapChars, safeMax / 2));

        String normalized = rawText.replace("\r\n", "\n").replace("\r", "\n").trim();
        List<Section> sections = parseSections(normalized);

        for (Section section : sections) {
            String heading = section.heading == null ? "" : section.heading.trim();
            String body = section.body == null ? "" : section.body.trim();

            if (heading.isEmpty() && body.isEmpty()) {
                continue;
            }
            if (body.isEmpty()) {
                result.add(heading);
                continue;
            }
            String full = heading.isEmpty() ? body : heading + "\n\n" + body;
            if (full.length() <= safeMax) {
                result.add(full);
                continue;
            }

            // 章节超长时，保留父标题前缀注入到每个子切片（Parent-Heading Context Injection）
            String headingPrefix = heading.isEmpty() ? "" : heading + "\n\n";
            int effectiveMax = Math.max(80, safeMax - headingPrefix.length());
            int effectiveOverlap = Math.min(safeOverlap, effectiveMax / 2);

            List<String> bodyChunks = splitBodyWithOverlap(body, effectiveMax, effectiveOverlap);
            for (String chunk : bodyChunks) {
                result.add(headingPrefix + chunk);
            }
        }
        return result;
    }

    private List<Section> parseSections(String text) {
        String[] lines = text.split("\n", -1);
        List<Section> sections = new ArrayList<>();

        String docTitlePrefix = "";
        String currentHeading = "";
        StringBuilder currentBody = new StringBuilder();
        boolean inCodeBlock = false;
        boolean hasSeenSection = false;

        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.startsWith("```")) {
                inCodeBlock = !inCodeBlock;
                currentBody.append(line).append("\n");
                continue;
            }

            if (!inCodeBlock && isHeadingLine(trimmed)) {
                String bodyStr = currentBody.toString().trim();

                // 若开头存在无正文的 H1 文档标题，且紧接着出现下一级标题，则将该标题并入首个章节前缀
                if (!hasSeenSection
                        && !currentHeading.isEmpty()
                        && bodyStr.isEmpty()
                        && currentHeading.startsWith("# ")
                        && trimmed.startsWith("##")) {
                    docTitlePrefix = currentHeading;
                    currentHeading = trimmed;
                    currentBody.setLength(0);
                    hasSeenSection = true;
                    continue;
                }

                if (!currentHeading.isEmpty() || !bodyStr.isEmpty()) {
                    String headingToEmit = combineDocTitle(docTitlePrefix, currentHeading);
                    docTitlePrefix = "";
                    sections.add(new Section(headingToEmit, bodyStr));
                    hasSeenSection = true;
                }
                currentHeading = trimmed;
                currentBody.setLength(0);
            } else {
                currentBody.append(line).append("\n");
            }
        }

        String finalBody = currentBody.toString().trim();
        if (!currentHeading.isEmpty() || !finalBody.isEmpty()) {
            String headingToEmit = combineDocTitle(docTitlePrefix, currentHeading);
            sections.add(new Section(headingToEmit, finalBody));
        }
        return sections;
    }

    private String combineDocTitle(String docTitlePrefix, String heading) {
        if (docTitlePrefix.isEmpty()) {
            return heading;
        }
        if (heading.isEmpty()) {
            return docTitlePrefix;
        }
        return docTitlePrefix + "\n" + heading;
    }

    private boolean isHeadingLine(String trimmed) {
        if (trimmed.isEmpty() || trimmed.length() > 80) {
            return false;
        }
        if (MD_HEADING_PATTERN.matcher(trimmed).matches()) {
            return true;
        }
        if (trimmed.length() <= 40
                && !trimmed.endsWith("。")
                && !trimmed.endsWith(";")
                && !trimmed.endsWith("；")
                && CN_CHAPTER_PATTERN.matcher(trimmed).matches()) {
            return true;
        }
        return false;
    }

    private List<String> splitBodyWithOverlap(String body, int maxChars, int overlapChars) {
        List<String> result = new ArrayList<>();
        String[] rawParagraphs = body.split("\n{2,}");
        List<String> segments = new ArrayList<>();

        for (String p : rawParagraphs) {
            String trimmed = p.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            if (trimmed.length() <= maxChars) {
                segments.add(trimmed);
            } else {
                segments.addAll(splitLongParagraph(trimmed, maxChars, overlapChars));
            }
        }

        StringBuilder buffer = new StringBuilder();
        for (String seg : segments) {
            if (buffer.isEmpty()) {
                buffer.append(seg);
            } else if (buffer.length() + 2 + seg.length() <= maxChars) {
                buffer.append("\n\n").append(seg);
            } else {
                result.add(buffer.toString().trim());
                String tail = extractOverlapTail(buffer.toString(), overlapChars);
                buffer.setLength(0);
                if (!tail.isEmpty() && tail.length() + 1 + seg.length() <= maxChars) {
                    buffer.append(tail).append("\n").append(seg);
                } else {
                    buffer.append(seg);
                }
            }
        }

        if (!buffer.isEmpty()) {
            result.add(buffer.toString().trim());
        }
        return result;
    }

    private List<String> splitLongParagraph(String text, int maxChars, int overlapChars) {
        List<String> parts = new ArrayList<>();
        int start = 0;
        int len = text.length();

        while (start < len) {
            int end = Math.min(start + maxChars, len);
            if (end < len) {
                int boundary = findSentenceBoundary(text, start + (maxChars / 2), end);
                if (boundary > start) {
                    end = boundary;
                }
            }
            String slice = text.substring(start, end).trim();
            if (!slice.isEmpty()) {
                parts.add(slice);
            }
            if (end >= len) {
                break;
            }
            int nextStart = end - overlapChars;
            if (nextStart <= start) {
                nextStart = end;
            }
            start = nextStart;
        }
        return parts;
    }

    private int findSentenceBoundary(String text, int minPos, int maxPos) {
        for (int i = maxPos - 1; i >= minPos; i--) {
            char c = text.charAt(i);
            if (c == '。' || c == '！' || c == '？' || c == '；' || c == '\n') {
                return i + 1;
            }
            if ((c == '.' || c == '!' || c == '?' || c == ';')
                    && i + 1 < text.length()
                    && Character.isWhitespace(text.charAt(i + 1))) {
                return i + 1;
            }
        }
        return -1;
    }

    private String extractOverlapTail(String text, int overlapChars) {
        if (overlapChars <= 0 || text.isEmpty()) {
            return "";
        }
        int start = Math.max(0, text.length() - overlapChars);
        String tail = text.substring(start).trim();
        int firstNewLine = tail.indexOf('\n');
        if (firstNewLine >= 0 && firstNewLine < tail.length() - 10) {
            return tail.substring(firstNewLine + 1).trim();
        }
        return tail;
    }

    private record Section(String heading, String body) {
    }
}
