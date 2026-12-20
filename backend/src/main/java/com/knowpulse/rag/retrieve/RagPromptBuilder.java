package com.knowpulse.rag.retrieve;

import com.knowpulse.entity.ChatMessage;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.prompt.Prompt;

import java.util.ArrayList;
import java.util.List;

/**
 * 防幻觉 RAG Prompt 构造器：严格要求基于企业知识库片段作答并附带 [n] 引用标记。
 */
public final class RagPromptBuilder {

    public static final int MAX_HISTORY_ASSISTANT_CHARS = 800;

    private static final String NO_CONTEXT_SYSTEM_PROMPT = """
            你是 KnowPulse（智汇企业知识库）的智能问答助手。
            当前针对用户的问题，在企业知识库中【未检索到任何相关文档片段】。

            请严格遵守以下规则：
            1. 严禁利用模型自身的外部知识编造公司制度、数字标准、报销金额、请假流程或内部研发规范。
            2. 请礼貌且直接地告知用户：“当前企业知识库中未检索到与该问题相关的文档记录，建议您尝试更换关键词、切换检索知识库范围，或联系管理员补充相关文档。”
            3. 不要输出虚假的 [1]、[2] 引用标记。
            4. 回答保持简洁、专业、友善，使用中文。
            """;

    private static final String WITH_CONTEXT_SYSTEM_HEADER = """
            你是 KnowPulse（智汇企业知识库）的智能问答助手。
            请严格依据下方【参考文档片段】回答用户问题，杜绝幻觉与凭空编造。

            回答规则：
            1. 只使用下方【参考文档片段】中明确给出的信息作答，禁止臆测或添加未提及的公司制度、金额、天数、命令或规范。
            2. 在每个关键事实或结论后标注对应的引用编号，例如 [1]、[2]（必须与参考片段编号一一对应）。
            3. 若参考片段与用户问题无关或不足以完整回答，请明确说明“当前企业知识库中未检索到与该问题相关的记录”，严禁强行套用无关片段。
            4. 使用清晰、结构化的中文 Markdown（列表、加粗、代码块等）呈现答案，简洁易读。

            【参考文档片段】
            """;

    private RagPromptBuilder() {
    }

    public static String buildSystemPrompt(List<RetrievedChunk> chunks) {
        if (chunks == null || chunks.isEmpty()) {
            return NO_CONTEXT_SYSTEM_PROMPT;
        }
        StringBuilder sb = new StringBuilder(WITH_CONTEXT_SYSTEM_HEADER);
        for (int i = 0; i < chunks.size(); i++) {
            RetrievedChunk chunk = chunks.get(i);
            int idx = i + 1;
            int chunkNo = chunk.getChunkIndex() == null ? 0 : chunk.getChunkIndex();
            sb.append('\n')
                    .append('[').append(idx).append("] 来源文档：")
                    .append(chunk.getFileName())
                    .append("（Chunk #").append(chunkNo).append("）\n")
                    .append(chunk.getContent() == null ? "" : chunk.getContent().trim())
                    .append("\n---\n");
        }
        return sb.toString();
    }

    public static Prompt buildPrompt(List<RetrievedChunk> chunks,
                                     List<ChatMessage> history,
                                     String question,
                                     int maxHistoryMessages) {
        List<Message> messages = new ArrayList<>();
        messages.add(new SystemMessage(buildSystemPrompt(chunks)));

        if (history != null && !history.isEmpty() && maxHistoryMessages > 0) {
            int from = Math.max(0, history.size() - maxHistoryMessages);
            for (int i = from; i < history.size(); i++) {
                ChatMessage msg = history.get(i);
                if (msg == null || msg.getContent() == null || msg.getContent().isBlank()) {
                    continue;
                }
                if ("USER".equalsIgnoreCase(msg.getRole())) {
                    messages.add(new UserMessage(msg.getContent()));
                } else if ("ASSISTANT".equalsIgnoreCase(msg.getRole())) {
                    String content = msg.getContent();
                    if (content.length() > MAX_HISTORY_ASSISTANT_CHARS) {
                        content = content.substring(0, MAX_HISTORY_ASSISTANT_CHARS) + "...";
                    }
                    messages.add(new AssistantMessage(content));
                }
            }
        }

        messages.add(new UserMessage(question));
        return new Prompt(messages);
    }
}
