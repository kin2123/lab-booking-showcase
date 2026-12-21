package com.lab.reservation.config;

import org.springframework.ai.document.MetadataMode;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.OpenAiEmbeddingModel;
import org.springframework.ai.openai.OpenAiEmbeddingOptions;
import org.springframework.ai.openai.api.OpenAiApi;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.retry.backoff.NoBackOffPolicy;
import org.springframework.retry.policy.SimpleRetryPolicy;
import org.springframework.retry.support.RetryTemplate;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.Map;

@Configuration
public class AiConfig {

    @Bean
    public OpenAiApi embeddingOpenAiApi(AppProperties properties) {
        return OpenAiApi.builder()
                .baseUrl(properties.getEmbedding().getBaseUrl())
                .apiKey(properties.getEmbedding().getApiKey())
                .embeddingsPath("/embeddings")
                .build();
    }

    @Bean
    public OpenAiEmbeddingModel openAiEmbeddingModel(@Qualifier("embeddingOpenAiApi") OpenAiApi api,
                                                      AppProperties properties) {
        OpenAiEmbeddingOptions options = OpenAiEmbeddingOptions.builder()
                .model(properties.getEmbedding().getModel())
                .build();
        return new OpenAiEmbeddingModel(api, MetadataMode.EMBED, options);
    }

    @Bean
    public OpenAiApi chatOpenAiApi(AppProperties properties) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(10));
        requestFactory.setReadTimeout(Duration.ofSeconds(properties.getLlm().getRequestTimeoutSeconds()));
        return OpenAiApi.builder()
                .baseUrl(properties.getLlm().getBaseUrl())
                .apiKey(properties.getLlm().getApiKey())
                .completionsPath("/chat/completions")
                .restClientBuilder(RestClient.builder().requestFactory(requestFactory))
                .build();
    }

    @Bean
    public OpenAiChatModel openAiChatModel(@Qualifier("chatOpenAiApi") OpenAiApi api,
                                           AppProperties properties) {
        OpenAiChatOptions options = OpenAiChatOptions.builder()
                .model(properties.getLlm().getModel())
                .temperature(0.2)
                .maxTokens(1000)
                .extraBody(Map.of("thinking", Map.of("type", "disabled")))
                .build();
        RetryTemplate retryTemplate = new RetryTemplate();
        retryTemplate.setRetryPolicy(new SimpleRetryPolicy(1));
        retryTemplate.setBackOffPolicy(new NoBackOffPolicy());
        return OpenAiChatModel.builder()
                .openAiApi(api)
                .defaultOptions(options)
                .retryTemplate(retryTemplate)
                .build();
    }
}
