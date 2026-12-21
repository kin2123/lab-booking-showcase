package com.lab.reservation.service;

import com.lab.reservation.config.AppProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * 基于 Spring AI OpenAiChatModel 的 GLM 适配层。
 *
 * <p>GLM 的 thinking 参数通过 OpenAiChatOptions.extraBody 传入；同步调用与
 * 流式调用都保留 25 秒级超时，由上层 RagGenerator 负责模型降级。</p>
 */
@Service
@RequiredArgsConstructor
public class GlmChatClient {

    private final OpenAiChatModel chatModel;
    private final AppProperties properties;

    public String generate(List<Map<String, String>> messages, String model) {
        try {
            Prompt prompt = new Prompt(toMessages(messages), options(model));
            ChatResponse response = Mono.fromCallable(() -> chatModel.call(prompt))
                    .subscribeOn(Schedulers.boundedElastic())
                    .timeout(timeout(model))
                    .block();
            return textOf(response);
        } catch (Exception exception) {
            throw new IllegalStateException("GLM 请求失败：" + rootMessage(exception), exception);
        }
    }

    public String stream(List<Map<String, String>> messages, String model, Consumer<String> onDelta) {
        try {
            Prompt prompt = new Prompt(toMessages(messages), options(model));
            StringBuilder answer = new StringBuilder();
            chatModel.stream(prompt)
                    .timeout(timeout(model))
                    .doOnNext(response -> {
                        String content = textOf(response);
                        if (!content.isEmpty()) {
                            answer.append(content);
                            onDelta.accept(content);
                        }
                    })
                    .blockLast();
            return answer.toString();
        } catch (Exception exception) {
            throw new IllegalStateException("GLM 流式请求失败：" + rootMessage(exception), exception);
        }
    }

    private List<Message> toMessages(List<Map<String, String>> messages) {
        return messages.stream().map(this::toMessage).toList();
    }

    private Message toMessage(Map<String, String> message) {
        String role = message.getOrDefault("role", "user");
        String content = message.getOrDefault("content", "");
        return switch (role) {
            case "system" -> new SystemMessage(content);
            case "assistant" -> new AssistantMessage(content);
            default -> new UserMessage(content);
        };
    }

    private OpenAiChatOptions options(String model) {
        return OpenAiChatOptions.builder()
                .model(model)
                .temperature(0.2)
                .maxTokens(1000)
                .extraBody(Map.of("thinking", Map.of("type", "disabled")))
                .build();
    }

    private Duration timeout(String model) {
        int configured = Math.max(10, properties.getLlm().getRequestTimeoutSeconds());
        int seconds = model.equals(properties.getLlm().getModel())
                ? Math.min(5, configured)
                : configured;
        return Duration.ofSeconds(seconds);
    }

    private String textOf(ChatResponse response) {
        if (response == null || response.getResult() == null || response.getResult().getOutput() == null) {
            return "";
        }
        String content = response.getResult().getOutput().getText();
        return content == null ? "" : content.strip();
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
