package com.lab.reservation;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuthIntegrationTest extends IntegrationTestBase {

    @Test
    void loginReturnsTokenAndUser() throws Exception {
        jsonPost("/api/auth/login", Map.of("username", "admin", "password", "FixtureOnly!1"), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.access_token").isNotEmpty())
                .andExpect(jsonPath("$.token_type").value("bearer"))
                .andExpect(jsonPath("$.user.username").value("admin"))
                .andExpect(jsonPath("$.user.role").value("admin"));
    }

    @Test
    void loginRejectsWrongPassword() throws Exception {
        jsonPost("/api/auth/login", Map.of("username", "admin", "password", "Wrong@123"), null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("用户名或密码错误"));
    }

    @Test
    void loginRejectsDisabledUser() throws Exception {
        jsonPost("/api/auth/login", Map.of("username", "disabled", "password", "FixtureOnly!2"), null)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value("账号已被禁用，请联系管理员"));
    }

    @Test
    void meRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void meReturnsCurrentUser() throws Exception {
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + studentToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("student"))
                .andExpect(jsonPath("$.real_name").value("测试学生"));
    }

    @Test
    void registerCreatesStudentAndReturnsToken() throws Exception {
        jsonPost("/api/auth/register", Map.of(
                "username", "newstudent",
                "password", "NewStu@123",
                "real_name", "新同学",
                "role", "student",
                "student_no", "S009"), null)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.access_token").isNotEmpty())
                .andExpect(jsonPath("$.user.role").value("student"));
    }

    @Test
    void registerRejectsDuplicateUsername() throws Exception {
        jsonPost("/api/auth/register", Map.of(
                "username", "student",
                "password", "NewStu@123",
                "real_name", "重复同学"), null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("用户名已存在"));
    }

    @Test
    void studentCannotListUsers() throws Exception {
        mockMvc.perform(get("/api/users").header("Authorization", "Bearer " + studentToken()))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminCanListUsers() throws Exception {
        mockMvc.perform(get("/api/users").header("Authorization", "Bearer " + adminToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(4))
                .andExpect(jsonPath("$.items").isArray());
    }

    @Test
    void changePasswordInvalidatesOldToken() throws Exception {
        String oldToken = studentToken();
        String response = jsonPost("/api/auth/change-password",
                Map.of("old_password", "FixtureOnly!2", "new_password", "Student@456"), oldToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.access_token").isNotEmpty())
                .andReturn().getResponse().getContentAsString();
        String newToken = objectMapper.readTree(response).get("access_token").asText();

        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + oldToken))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + newToken))
                .andExpect(status().isOk());
    }

    @Test
    void updateProfileChangesRealName() throws Exception {
        mockMvc.perform(put("/api/auth/me")
                        .header("Authorization", "Bearer " + studentToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("phone", "00000000000"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.phone").value("00000000000"));
    }

    @Test
    void adminCanDisableUserButNotSelf() throws Exception {
        mockMvc.perform(patch("/api/users/3/status").param("status", "disabled")
                        .header("Authorization", "Bearer " + adminToken()))
                .andExpect(status().isOk());
        mockMvc.perform(patch("/api/users/1/status").param("status", "disabled")
                        .header("Authorization", "Bearer " + adminToken()))
                .andExpect(status().isBadRequest());
    }
}
