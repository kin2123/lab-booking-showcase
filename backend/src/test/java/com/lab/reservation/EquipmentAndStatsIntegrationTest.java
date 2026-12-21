package com.lab.reservation;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.time.LocalDate;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class EquipmentAndStatsIntegrationTest extends IntegrationTestBase {

    @Test
    void listsLabsAndCountsEquipment() throws Exception {
        mockMvc.perform(get("/api/labs").header("Authorization", "Bearer " + studentToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].equipment_count").isNumber());
    }

    @Test
    void rejectsDuplicateLabCode() throws Exception {
        jsonPost("/api/labs", Map.of(
                "name", "重复实验室", "code", "LAB-T01", "building", "F1", "room", "A101",
                "capacity", 10, "open_time", "08:00:00", "close_time", "18:00:00"), adminToken())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("实验室编号已存在"));
    }

    @Test
    void cannotDeleteLabWithEquipment() throws Exception {
        mockMvc.perform(delete("/api/labs/1").header("Authorization", "Bearer " + adminToken()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void listsAndFiltersEquipment() throws Exception {
        mockMvc.perform(get("/api/equipment").header("Authorization", "Bearer " + studentToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(4));
        mockMvc.perform(get("/api/equipment").param("category_id", "1")
                        .header("Authorization", "Bearer " + studentToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2));
    }

    @Test
    void equipmentDetailIncludesRelatedNames() throws Exception {
        mockMvc.perform(get("/api/equipment/1").header("Authorization", "Bearer " + studentToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("EQ-T001"))
                .andExpect(jsonPath("$.category_name").value("分析仪器"))
                .andExpect(jsonPath("$.lab_name").value("生物医学实验室"));
    }

    @Test
    void rejectsDuplicateEquipmentCode() throws Exception {
        jsonPost("/api/equipment", Map.of(
                "code", "EQ-T001", "name", "重复设备", "category_id", 1, "lab_id", 1,
                "max_hours", 4, "advance_days", 7, "requires_approval", true), adminToken())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("设备编号已存在"));
    }

    @Test
    void adminCanSetEquipmentMaintenance() throws Exception {
        mockMvc.perform(patch("/api/equipment/1/status").param("status", "maintenance")
                        .header("Authorization", "Bearer " + adminToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("设备状态已更新"));
    }

    @Test
    void listsMaintenanceRecords() throws Exception {
        mockMvc.perform(get("/api/equipment/3/maintenance")
                        .header("Authorization", "Bearer " + studentToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].title").value("测试维护记录"));
    }

    @Test
    void cannotDeleteEquipmentWithMaintenance() throws Exception {
        mockMvc.perform(delete("/api/equipment/3").header("Authorization", "Bearer " + adminToken()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void listsCategories() throws Exception {
        mockMvc.perform(get("/api/categories").header("Authorization", "Bearer " + studentToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void statsOverviewReturnsCounts() throws Exception {
        mockMvc.perform(get("/api/stats/overview").header("Authorization", "Bearer " + adminToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total_equipment").value(4))
                .andExpect(jsonPath("$.total_labs").value(3))
                .andExpect(jsonPath("$.total_users").value(4));
    }

    @Test
    void statsTrendReturnsRequestedDays() throws Exception {
        mockMvc.perform(get("/api/stats/booking-trend").param("days", "7")
                        .header("Authorization", "Bearer " + adminToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(7));
    }

    @Test
    void statsCategoryDistributionReturnsAllCategories() throws Exception {
        mockMvc.perform(get("/api/stats/category-distribution")
                        .header("Authorization", "Bearer " + studentToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void availabilityRejectsInvalidDate() throws Exception {
        mockMvc.perform(get("/api/equipment/1/availability").param("date", "not-a-date")
                        .header("Authorization", "Bearer " + studentToken()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void adminCanCreateLab() throws Exception {
        mockMvc.perform(post("/api/labs")
                        .header("Authorization", "Bearer " + adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "新实验室", "code", "LAB-T99", "building", "F9", "room", "A901",
                                "capacity", 12, "open_time", "09:00:00", "close_time", "17:00:00"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("LAB-T99"));
    }

    @Test
    void availabilityDateParsesIsoDate() throws Exception {
        mockMvc.perform(get("/api/equipment/1/availability")
                        .param("date", LocalDate.now().plusDays(1).toString())
                        .header("Authorization", "Bearer " + studentToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slots").isArray());
    }
}
