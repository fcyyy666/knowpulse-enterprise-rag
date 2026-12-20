package com.knowpulse.rag.ingest;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

@Component
public class TextChunker {

    private static final Pattern MD_HEADING_PATTERN = Pattern.compile("^(#{1,6})\\s+\\S.*$");
    private static final Pattern CN_CHAPTER_PATTERN = Pattern.compile(
            "^(?:第[一二三四五六七八九十百0-9]+[章节篇]\\s*\\S.*|[一二三四五六七八九十]+[、.．]\\s*\\S.*)$"
    );
    private static final Pattern HR_LINE_PATTERN = Pattern.compile("^[-*_]{3,}$");
    private static final int MAX_MERGEABLE_PREFACE_CHARS = 180;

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
        ParsedDocument doc = parseDocument(normalized);

        if (doc.chapters.isEmpty()) {
            String flat = doc.preface.trim();
            if (!flat.isEmpty()) {
                if (flat.length() <= safeMax) {
                    result.add(flat);
                } else {
                    result.addAll(splitBodyWithOverlap(flat, safeMax, safeOverlap));
                }
            }
            return result;
        }

        List<String> chapterChunks = new ArrayList<>();
        for (Chapter chapter : doc.chapters) {
            chapterChunks.addAll(chunkChapter(chapter, safeMax, safeOverlap));
        }

        String preface = doc.preface.trim();
        if (!preface.isEmpty()) {
            if (!chapterChunks.isEmpty()
                    && preface.length() <= MAX_MERGEABLE_PREFACE_CHARS
                    && preface.length() + 2 + chapterChunks.get(0).length() <= safeMax) {
                chapterChunks.set(0, preface + "\n\n" + chapterChunks.get(0));
            } else {
                result.add(preface);
            }
        }

        result.addAll(chapterChunks);

        if (result.isEmpty()) {
            String fallback = stripHorizontalRules(normalized);
            if (!fallback.isEmpty()) {
                result.add(fallback);
            }
        }
        return result;
    }

    private ParsedDocument parseDocument(String text) {
        String[] lines = text.split("\n", -1);
        StringBuilder prefaceBuf = new StringBuilder();
        List<Chapter> chapters = new ArrayList<>();

        Chapter currentChapter = null;
        SubSection currentSub = null;
        StringBuilder bodyBuf = new StringBuilder();
        boolean inCodeBlock = false;

        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.startsWith("```")) {
                inCodeBlock = !inCodeBlock;
                bodyBuf.append(line).append("\n");
                continue;
            }
            if (!inCodeBlock && HR_LINE_PATTERN.matcher(trimmed).matches()) {
                // 跳过纯 Markdown 分隔线，避免在切片首尾残留噪音
                continue;
            }

            int level = inCodeBlock ? 0 : headingLevel(trimmed);
            if (level == 2) {
                flushCurrentBody(prefaceBuf, currentChapter, currentSub, bodyBuf.toString().trim());
                bodyBuf.setLength(0);
                currentSub = null;
                currentChapter = new Chapter(trimmed);
                chapters.add(currentChapter);
            } else if (level >= 3 && currentChapter != null) {
                flushCurrentBody(prefaceBuf, currentChapter, currentSub, bodyBuf.toString().trim());
                bodyBuf.setLength(0);
                currentSub = new SubSection(trimmed);
                currentChapter.subSections.add(currentSub);
            } else {
                bodyBuf.append(line).append("\n");
            }
        }

        flushCurrentBody(prefaceBuf, currentChapter, currentSub, bodyBuf.toString().trim());
        return new ParsedDocument(prefaceBuf.toString().trim(), chapters);
    }

    private void flushCurrentBody(StringBuilder prefaceBuf, Chapter chapter, SubSection sub, String body) {
        if (body.isEmpty()) {
            return;
        }
        if (chapter == null) {
            if (!prefaceBuf.isEmpty()) {
                prefaceBuf.append("\n\n");
            }
            prefaceBuf.append(body);
        } else if (sub != null) {
            sub.body = sub.body.isEmpty() ? body : sub.body + "\n\n" + body;
        } else {
            chapter.directBody = chapter.directBody.isEmpty() ? body : chapter.directBody + "\n\n" + body;
        }
    }

    private List<String> chunkChapter(Chapter chapter, int safeMax, int safeOverlap) {
        List<String> chunks = new ArrayList<>();
        String fullChapter = buildFullChapterText(chapter);
        if (fullChapter.isEmpty()) {
            return chunks;
        }
        if (fullChapter.length() <= safeMax) {
            chunks.add(fullChapter);
            return chunks;
        }

        if (chapter.subSections.isEmpty()) {
            String prefix = chapter.heading + "\n\n";
            int effectiveMax = Math.max(80, safeMax - prefix.length());
            int effectiveOverlap = Math.min(safeOverlap, effectiveMax / 2);
            for (String piece : splitBodyWithOverlap(chapter.directBody, effectiveMax, effectiveOverlap)) {
                chunks.add(prefix + piece);
            }
            return chunks;
        }

        // 章节超长且包含子节（###）：按子节语义聚合并保留父章标题上下文
        StringBuilder buffer = new StringBuilder();
        buffer.append(chapter.heading);
        if (!chapter.directBody.isEmpty()) {
            String candidate = buffer + "\n\n" + chapter.directBody;
            if (candidate.length() <= safeMax) {
                buffer.append("\n\n").append(chapter.directBody);
            } else {
                String prefix = chapter.heading + "\n\n";
                int effMax = Math.max(80, safeMax - prefix.length());
                int effOverlap = Math.min(safeOverlap, effMax / 2);
                for (String piece : splitBodyWithOverlap(chapter.directBody, effMax, effOverlap)) {
                    chunks.add(prefix + piece);
                }
                buffer.setLength(0);
                buffer.append(chapter.heading);
            }
        }

        for (SubSection sub : chapter.subSections) {
            String subText = sub.body.isEmpty() ? sub.heading : sub.heading + "\n\n" + sub.body;
            if (buffer.isEmpty()) {
                buffer.append(chapter.heading);
            }
            String joined = buffer + "\n\n" + subText;
            if (joined.length() <= safeMax) {
                buffer.setLength(0);
                buffer.append(joined);
                continue;
            }

            if (!buffer.toString().equals(chapter.heading)) {
                chunks.add(buffer.toString().trim());
                buffer.setLength(0);
                buffer.append(chapter.heading);
            }

            String singleWithParent = chapter.heading + "\n\n" + subText;
            if (singleWithParent.length() <= safeMax) {
                buffer.setLength(0);
                buffer.append(singleWithParent);
            } else {
                String subPrefix = chapter.heading + "\n" + sub.heading + "\n\n";
                int effMax = Math.max(80, safeMax - subPrefix.length());
                int effOverlap = Math.min(safeOverlap, effMax / 2);
                if (sub.body.isEmpty()) {
                    chunks.add(chapter.heading + "\n" + sub.heading);
                } else {
                    for (String piece : splitBodyWithOverlap(sub.body, effMax, effOverlap)) {
                        chunks.add(subPrefix + piece);
                    }
                }
                buffer.setLength(0);
                buffer.append(chapter.heading);
            }
        }

        if (!buffer.isEmpty() && !buffer.toString().equals(chapter.heading)) {
            chunks.add(buffer.toString().trim());
        }
        return chunks;
    }

    private String buildFullChapterText(Chapter chapter) {
        StringBuilder sb = new StringBuilder();
        sb.append(chapter.heading);
        if (!chapter.directBody.isEmpty()) {
            sb.append("\n\n").append(chapter.directBody);
        }
        for (SubSection sub : chapter.subSections) {
            sb.append("\n\n").append(sub.heading);
            if (!sub.body.isEmpty()) {
                sb.append("\n\n").append(sub.body);
            }
        }
        return sb.toString().trim();
    }

    private int headingLevel(String trimmed) {
        if (trimmed.isEmpty() || trimmed.length() > 80) {
            return 0;
        }
        var mdMatcher = MD_HEADING_PATTERN.matcher(trimmed);
        if (mdMatcher.matches()) {
            return mdMatcher.group(1).length();
        }
        if (trimmed.length() <= 40
                && !trimmed.endsWith("。")
                && !trimmed.endsWith(";")
                && !trimmed.endsWith("；")
                && CN_CHAPTER_PATTERN.matcher(trimmed).matches()) {
            return 2;
        }
        return 0;
    }

    private String stripHorizontalRules(String text) {
        String[] lines = text.split("\n", -1);
        StringBuilder sb = new StringBuilder();
        for (String line : lines) {
            if (!HR_LINE_PATTERN.matcher(line.trim()).matches()) {
                sb.append(line).append("\n");
            }
        }
        return sb.toString().trim();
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

    private record ParsedDocument(String preface, List<Chapter> chapters) {
    }

    private static final class Chapter {
        private final String heading;
        private String directBody = "";
        private final List<SubSection> subSections = new ArrayList<>();

        private Chapter(String heading) {
            this.heading = heading;
        }
    }

    private static final class SubSection {
        private final String heading;
        private String body = "";

        private SubSection(String heading) {
            this.heading = heading;
        }
    }
}
