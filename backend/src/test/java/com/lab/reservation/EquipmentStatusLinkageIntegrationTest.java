package com.lab.reservation;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class EquipmentStatusLinkageIntegrationTest extends IntegrationTestBase {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void editingEquipmentToMaintenanceCancelsBookingsAndWaitlists() throws Exception {
        long bookingId = insertBooking("B-LINKAGE-APPROVED", "approved");
        long waitlistId = insertWaitlist();

        mockMvc.perform(put("/api/equipment/1")
                        .header("Authorization", "Bearer " + adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(equipmentBody("maintenance"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("maintenance"));

        assertThat(bookingStatus(bookingId)).isEqualTo("cancelled");
        assertThat(waitlistStatus(waitlistId)).isEqualTo("expired");
    }

    @Test
    void editingEquipmentWithAvailableStatusKeepsBookings() throws Exception {
        long bookingId = insertBooking("B-LINKAGE-KEPT", "approved");

        mockMvc.perform(put("/api/equipment/1")
                        .header("Authorization", "Bearer " + adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(equipmentBody("available"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("available"));

        assertThat(bookingStatus(bookingId)).isEqualTo("approved");
    }

    private Map<String, Object> equipmentBody(String status) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("code", "EQ-T001");
        body.put("name", "高速冷冻离心机");
        body.put("category_id", 1);
        body.put("lab_id", 2);
        body.put("brand", "Eppendorf");
        body.put("model", "5424 R");
        body.put("description", "测试设备");
        body.put("specs", "{}");
        body.put("status", status);
        body.put("max_hours", 4);
        body.put("advance_days", 7);
        body.put("requires_approval", true);
        body.put("custodian", "实验室管理员");
        return body;
    }

    private long insertBooking(String bookingNo, String bookingStatus) {
        LocalDateTime start = tomorrowAtTen();
        jdbcTemplate.update("""
                INSERT INTO bookings (booking_no, user_id, equipment_id, lab_id, start_time, end_time,
                    purpose, attendees, status, approved_at)
                VALUES (?, 2, 1, 2, ?, ?, '状态联动测试', 1, ?, NOW())
                """, bookingNo, start, start.plusHours(1), bookingStatus);
        return jdbcTemplate.queryForObject(
                "SELECT id FROM bookings WHERE booking_no = ?", Long.class, bookingNo);
    }

    private long insertWaitlist() {
        LocalDateTime start = tomorrowAtTen();
        jdbcTemplate.update("""
                INSERT INTO waitlists (user_id, equipment_id, lab_id, start_time, end_time,
                    purpose, attendees, status)
                VALUES (3, 1, 2, ?, ?, '候补状态联动测试', 1, 'waiting')
                """, start, start.plusHours(1));
        return jdbcTemplate.queryForObject(
                "SELECT id FROM waitlists WHERE purpose = '候补状态联动测试'", Long.class);
    }

    private LocalDateTime tomorrowAtTen() {
        return LocalDateTime.now().plusDays(1).withHour(10).withMinute(0).withSecond(0).withNano(0);
    }

    private String bookingStatus(long id) {
        return jdbcTemplate.queryForObject("SELECT status FROM bookings WHERE id = ?", String.class, id);
    }

    private String waitlistStatus(long id) {
        return jdbcTemplate.queryForObject("SELECT status FROM waitlists WHERE id = ?", String.class, id);
    }
}
