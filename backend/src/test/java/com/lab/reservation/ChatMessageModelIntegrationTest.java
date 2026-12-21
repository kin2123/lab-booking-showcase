package com.lab.reservation;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ChatMessageModelIntegrationTest extends IntegrationTestBase {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void seedSession() {
        jdbcTemplate.update("""
                INSERT INTO chat_sessions (id, user_id, title, created_at, updated_at)
                VALUES (9001, 1, '模型测试会话', NOW(), NOW())
                """);
    }

    @Test
    void assistantMessageReturnsPersistedModel() throws Exception {
        jdbcTemplate.update("""
                INSERT INTO chat_messages (session_id, role, content, citations, latency_ms, model, created_at)
                VALUES (9001, 'assistant', '测试回答', '[]', 120, 'glm-4-flash', NOW())
                """);

        mockMvc.perform(get("/api/chat/sessions/9001")
                        .header("Authorization", "Bearer " + adminToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.messages[0].model").value("glm-4-flash"));
    }

    @Test
    void legacyMessageWithoutModelStillLoads() throws Exception {
        jdbcTemplate.update("""
                INSERT INTO chat_messages (session_id, role, content, citations, latency_ms, model, created_at)
                VALUES (9001, 'assistant', '旧回答', '[]', 100, NULL, NOW())
                """);

        mockMvc.perform(get("/api/chat/sessions/9001")
                        .header("Authorization", "Bearer " + adminToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.messages[0].content").value("旧回答"))
                .andExpect(jsonPath("$.messages[0].model").value(nullValue()));
    }
}
