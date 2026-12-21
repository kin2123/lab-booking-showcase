package com.lab.reservation.service;

import com.lab.reservation.config.AppProperties;
import com.lab.reservation.dto.KnowledgeDtos.SearchHitDto;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.regex.Pattern;

@Slf4j
@Service
@RequiredArgsConstructor
public class RagGenerator {

    public static final String SYSTEM_PROMPT = """
            你是实验室设备预约系统内置的知识库问答助手。你的职责是依据检索到的实验室制度、设备手册和操作规范回答问题。

            回答要求：
            1. 只使用给出的参考资料，不要编造资料中没有的参数、步骤或规定。
            2. 每个关键结论后用 [编号] 标注来源，例如 [1]、[2]；编号必须与参考资料一致。
            3. 先给出直接结论，再分点说明操作步骤或注意事项，语言简洁、准确。
            4. 如果参考资料不足以回答，明确说明“知识库中未找到相关规定”，并建议联系实验室管理员，不要猜测。
            5. 涉及高压、高温、强磁、生物样本、危险化学品等操作时，必须提醒遵守安全规范。
            6. 如果问题与实验室设备、预约、安全或管理制度无关，礼貌说明你的职责范围。
            """;

    private static final Set<String> UNANSWERABLE_MARKERS = Set.of(
            "知识库中未找到相关规定", "未找到相关规定", "未找到相关", "没有找到相关",
            "无法根据参考资料", "无法回答", "无法确定", "资料不足");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    private final GlmChatClient chatClient;
    private final AppProperties properties;
    private volatile long primaryBlockedUntil = 0;

    public record ChatTurn(String role, String content) {
    }

    public record GeneratedAnswer(String answer, String mode, String model) {
    }

    public GeneratedAnswer generate(String question, List<SearchHitDto> hits, List<ChatTurn> history) {
        if (hits == null || hits.isEmpty()) {
            return new GeneratedAnswer(fallbackAnswer(List.of()), "no_context", "");
        }
        List<Map<String, String>> messages = buildMessages(question, hits, history);
        for (String model : candidateModels()) {
            try {
                String content = chatClient.generate(messages, model);
                if (content != null && !content.isBlank()) {
                    return new GeneratedAnswer(content, "llm:" + model, model);
                }
            } catch (Exception exception) {
                if (model.equals(properties.getLlm().getModel())) {
                    primaryBlockedUntil = System.currentTimeMillis() + 60_000;
                }
                log.warn("Model {} failed: {}", model, rootMessage(exception));
            }
        }
        return new GeneratedAnswer(fallbackAnswer(hits), "extractive_fallback", "");
    }

    public String stream(String question, List<SearchHitDto> hits, List<ChatTurn> history,
                         Consumer<String> onDelta, AtomicReference<String> modeRef,
                         AtomicReference<String> modelRef) {
        if (hits == null || hits.isEmpty()) {
            String answer = fallbackAnswer(List.of());
            onDelta.accept(answer);
            modeRef.set("no_context");
            modelRef.set("");
            return answer;
        }
        List<Map<String, String>> messages = buildMessages(question, hits, history);
        for (String model : candidateModels()) {
            StringBuilder answer = new StringBuilder();
            try {
                String content = chatClient.stream(messages, model, delta -> {
                    answer.append(delta);
                    onDelta.accept(delta);
                });
                if (content != null && !content.isBlank()) {
                    modeRef.set("llm:" + model);
                    modelRef.set(model);
                    return content;
                }
            } catch (Exception exception) {
                if (model.equals(properties.getLlm().getModel())) {
                    primaryBlockedUntil = System.currentTimeMillis() + 60_000;
                }
                log.warn("Streaming model {} failed: {}", model, rootMessage(exception));
                if (!answer.isEmpty()) {
                    String suffix = "\n\n（回答生成中断，请稍后重试。）";
                    onDelta.accept(suffix);
                    modeRef.set("llm:" + model);
                    modelRef.set(model);
                    return answer + suffix;
                }
            }
        }
        String answer = fallbackAnswer(hits);
        onDelta.accept(answer);
        modeRef.set("extractive_fallback");
        modelRef.set("");
        return answer;
    }

    public boolean isUnanswerable(String answer) {
        return answer != null && UNANSWERABLE_MARKERS.stream().anyMatch(answer::contains);
    }

    public String buildContext(List<SearchHitDto> hits) {
        StringBuilder context = new StringBuilder();
        for (int index = 0; index < hits.size(); index++) {
            SearchHitDto hit = hits.get(index);
            context.append('[').append(index + 1).append("] 文档《")
                    .append(hit.documentTitle()).append("》 章节：")
                    .append(hit.section() == null ? "" : hit.section()).append('\n')
                    .append(hit.content()).append("\n\n");
        }
        return context.toString();
    }

    private List<Map<String, String>> buildMessages(String question, List<SearchHitDto> hits,
                                                    List<ChatTurn> history) {
        List<Map<String, String>> messages = new ArrayList<>();
        messages.add(Map.of("role", "system", "content", SYSTEM_PROMPT));
        if (history != null) {
            int from = Math.max(0, history.size() - 4);
            for (ChatTurn turn : history.subList(from, history.size())) {
                if ("assistant".equals(turn.role())) {
                    messages.add(Map.of("role", "assistant", "content", turn.content()));
                } else if ("user".equals(turn.role())) {
                    messages.add(Map.of("role", "user", "content", turn.content()));
                }
            }
        }
        messages.add(Map.of("role", "user", "content",
                "参考资料：\n" + buildContext(hits)
                        + "\n用户问题：" + question + "\n\n请严格依据参考资料回答，并标注引用编号。"));
        return messages;
    }

    private List<String> candidateModels() {
        Set<String> models = new LinkedHashSet<>();
        if (System.currentTimeMillis() >= primaryBlockedUntil) {
            models.add(properties.getLlm().getModel());
        }
        models.addAll(properties.getLlm().getFallbackModels());
        return new ArrayList<>(models);
    }

    private String fallbackAnswer(List<SearchHitDto> hits) {
        if (hits.isEmpty()) {
            return "知识库中暂未找到与该问题相关的资料，建议联系实验室管理员确认。";
        }
        StringBuilder answer = new StringBuilder("根据知识库检索到的资料，整理如下：\n\n");
        for (int index = 0; index < Math.min(3, hits.size()); index++) {
            String snippet = WHITESPACE.matcher(hits.get(index).content()).replaceAll(" ").strip();
            if (snippet.length() > 180) {
                snippet = snippet.substring(0, 180) + "……";
            }
            answer.append(index + 1).append(". ").append(snippet)
                    .append(" [").append(index + 1).append("]\n");
        }
        answer.append("\n以上内容来自知识库原文，建议结合设备手册和现场指导教师要求执行。");
        return answer.toString();
    }

    private String rootMessage(Exception exception) {
        Throwable current = exception;
        while (current.getCause() != null) {
            current = current.getCause();
        }
        String message = current.getMessage();
        return message == null || message.isBlank() ? current.getClass().getSimpleName() : message;
    }
}
