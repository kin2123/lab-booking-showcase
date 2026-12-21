package com.lab.reservation;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ChatLocalIntegrationTest extends IntegrationTestBase {

    @Test
    void suggestionsReturnSixQuestions() throws Exception {
        mockMvc.perform(get("/api/chat/suggestions").header("Authorization", "Bearer " + studentToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(6));
    }

    @Test
    void greetingUsesLocalAnswerWithoutModel() throws Exception {
        jsonPost("/api/chat/ask", Map.of("question", "你好"), studentToken())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mode").value("local"))
                .andExpect(jsonPath("$.answer").value(org.hamcrest.Matchers.containsString("实验室知识助手")))
                .andExpect(jsonPath("$.session_id").isNumber());
    }

    @Test
    void identityQuestionAnswersCurrentUser() throws Exception {
        jsonPost("/api/chat/ask", Map.of("question", "我是谁"), studentToken())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mode").value("local"))
                .andExpect(jsonPath("$.answer").value(org.hamcrest.Matchers.containsString("测试学生")));
    }

    @Test
    void unknownQuestionWithoutKnowledgeReturnsNoContext() throws Exception {
        jsonPost("/api/chat/ask", Map.of("question", "离心机怎么配平"), studentToken())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mode").value("no_context"))
                .andExpect(jsonPath("$.answer").value(org.hamcrest.Matchers.containsString("暂未找到")));
    }

    @Test
    void sessionsListAndDetailContainMessages() throws Exception {
        String response = jsonPost("/api/chat/ask", Map.of("question", "你好"), studentToken())
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        long sessionId = objectMapper.readTree(response).get("session_id").asLong();

        mockMvc.perform(get("/api/chat/sessions").header("Authorization", "Bearer " + studentToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(sessionId))
                .andExpect(jsonPath("$[0].message_count").value(2));

        mockMvc.perform(get("/api/chat/sessions/" + sessionId)
                        .header("Authorization", "Bearer " + studentToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.messages.length()").value(2));
    }

    @Test
    void sessionCannotBeReadByAnotherUser() throws Exception {
        String response = jsonPost("/api/chat/ask", Map.of("question", "你好"), studentToken())
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        long sessionId = objectMapper.readTree(response).get("session_id").asLong();
        mockMvc.perform(get("/api/chat/sessions/" + sessionId)
                        .header("Authorization", "Bearer " + teacherToken()))
                .andExpect(status().isNotFound());
    }

    @Test
    void sessionCanBeDeleted() throws Exception {
        String response = jsonPost("/api/chat/ask", Map.of("question", "你好"), studentToken())
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        long sessionId = objectMapper.readTree(response).get("session_id").asLong();
        mockMvc.perform(delete("/api/chat/sessions/" + sessionId)
                        .header("Authorization", "Bearer " + studentToken()))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/chat/sessions").header("Authorization", "Bearer " + studentToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }
}
