package com.lab.reservation;

import com.lab.reservation.config.AiConfig;
import com.lab.reservation.config.AppProperties;
import org.junit.jupiter.api.Test;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.api.OpenAiApi;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class AiChatOptionsTest {

    @Test
    void chatModelDisablesThinkingAndUsesExpectedDefaults() {
        AppProperties properties = new AppProperties();
        OpenAiApi api = OpenAiApi.builder()
                .baseUrl("http://localhost")
                .apiKey("test-key")
                .build();
        OpenAiChatModel model = new AiConfig().openAiChatModel(api, properties);

        OpenAiChatOptions options = (OpenAiChatOptions) model.getDefaultOptions();
        assertThat(options.getModel()).isEqualTo("glm-4.7-flash");
        assertThat(options.getTemperature()).isEqualTo(0.2);
        assertThat(options.getMaxTokens()).isEqualTo(1000);
        assertThat(options.getExtraBody()).containsEntry("thinking", Map.of("type", "disabled"));
    }
}
