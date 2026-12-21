package com.lab.reservation;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 安全加固回归测试。
 *
 * <p>本类对应评审报告中的 P0/P1 修复项，目的是把「修好了」这个结论固化成可重复执行的断言，
 * 避免以后改代码时无声回归。每个用例都对应一条具体的攻击面或数据一致性风险：
 *
 * <ul>
 *   <li>注销后旧令牌立即失效（tokenVersion 机制）；</li>
 *   <li>角色 / 账号状态入参白名单，防止写入非法值导致权限判断落空；</li>
 *   <li>编辑设备时不传 status 必须保留原状态，不能把「维护中」悄悄改回「可用」；</li>
 *   <li>分页 size 上限，防止认证用户用超大 page_size 放大查询成本。</li>
 * </ul>
 */
class SecurityHardeningIntegrationTest extends IntegrationTestBase {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    /** 注销必须让「已签发」的令牌立刻失效，而不是只清浏览器缓存。 */
    @Test
    void logoutInvalidatesIssuedToken() throws Exception {
        String token = login("student", "FixtureOnly!2");

        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/auth/logout").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("已退出登录"));

        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    /** 角色必须落库为 student/teacher/admin 之一，写成 "Admin" 会让所有 equals 判断落空。 */
    @Test
    void updateRoleRejectsUnknownValue() throws Exception {
        mockMvc.perform(patch("/api/users/2/role").param("role", "Admin")
                        .header("Authorization", "Bearer " + adminToken()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("角色只能是 student、teacher 或 admin"));

        mockMvc.perform(patch("/api/users/2/role").param("role", "superuser")
                        .header("Authorization", "Bearer " + adminToken()))
                .andExpect(status().isBadRequest());
    }

    /** 账号状态同理：写 "Active" 会让登录与鉴权判断全部失效。 */
    @Test
    void updateUserStatusRejectsUnknownValue() throws Exception {
        mockMvc.perform(patch("/api/users/2/status").param("status", "Active")
                        .header("Authorization", "Bearer " + adminToken()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("账号状态只能是 active 或 disabled"));
    }

    /** 设备状态同理，且 updateStatus 接口要校验。 */
    @Test
    void updateEquipmentStatusRejectsUnknownValue() throws Exception {
        mockMvc.perform(patch("/api/equipment/3/status").param("status", "AVAILABLE")
                        .header("Authorization", "Bearer " + adminToken()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("设备状态只能是 available、maintenance 或 disabled"));
    }

    /**
     * 编辑设备时请求体不带 status，必须保留原状态。
     *
     * <p>此前的实现是 {@code status == null ? "available" : status}，等于把「维护中/停用」的设备
     * 静默重置为可预约，属于数据一致性缺陷。
     */
    @Test
    void editingEquipmentWithoutStatusKeepsCurrentStatus() throws Exception {
        Map<String, Object> body = new HashMap<>();
        body.put("code", "EQ-T003");
        body.put("name", "维护中的设备");
        body.put("category_id", 1);
        body.put("lab_id", 1);
        body.put("max_hours", 4);
        body.put("advance_days", 7);
        body.put("requires_approval", true);
        // 刻意不带 status

        mockMvc.perform(put("/api/equipment/3")
                        .header("Authorization", "Bearer " + adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("maintenance"));

        mockMvc.perform(get("/api/equipment/3").header("Authorization", "Bearer " + adminToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("maintenance"));
    }

    /** 请求体里的 status 也不能写非法值（Bean Validation 兜底）。 */
    @Test
    void editingEquipmentRejectsIllegalStatusValue() throws Exception {
        Map<String, Object> body = new HashMap<>();
        body.put("code", "EQ-T003");
        body.put("name", "维护中的设备");
        body.put("category_id", 1);
        body.put("lab_id", 1);
        body.put("max_hours", 4);
        body.put("advance_days", 7);
        body.put("status", "AVAILABLE");

        mockMvc.perform(put("/api/equipment/3")
                        .header("Authorization", "Bearer " + adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isBadRequest());
    }

    /**
     * page_size 必须被服务端钳制到 200 以内。
     *
     * <p>先灌入 210 条历史预约，再用 page_size=1000 请求：若没有上限，返回条数会是 210+。
     */
    @Test
    void pageSizeIsCappedAtServerLimit() throws Exception {
        List<Object[]> rows = new ArrayList<>();
        LocalDateTime base = LocalDateTime.now().minusDays(30);
        for (int i = 0; i < 210; i++) {
            LocalDateTime start = base.plusMinutes(i * 30L);
            rows.add(new Object[]{
                    "BULK" + i, 2, 2, 1, start, start.plusMinutes(20), "批量分页测试", 1, "expired"
            });
        }
        jdbcTemplate.batchUpdate(
                "INSERT INTO bookings (booking_no, user_id, equipment_id, lab_id, start_time, end_time,"
                        + " purpose, attendees, status) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                rows);

        String response = mockMvc.perform(get("/api/bookings")
                        .param("page", "1")
                        .param("page_size", "1000")
                        .header("Authorization", "Bearer " + adminToken()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        JsonNode node = objectMapper.readTree(response);
        assertThat(node.get("total").asLong()).isGreaterThanOrEqualTo(210L);
        // PageResponse 的字段名是 items（不是 records）
        assertThat(node.get("items")).hasSize(200);
    }

    /** 登录并取出 access_token，避免每个用例重复写解析逻辑。 */
    private String login(String username, String password) throws Exception {
        String response = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("username", username, "password", password))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).get("access_token").asText();
    }
}
