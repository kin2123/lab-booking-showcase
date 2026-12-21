package com.lab.reservation;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class BookingIntegrationTest extends IntegrationTestBase {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String start() {
        return LocalDateTime.of(LocalDate.now().plusDays(1), LocalTime.of(10, 0)).toString();
    }

    private String end() {
        return LocalDateTime.of(LocalDate.now().plusDays(1), LocalTime.of(11, 0)).toString();
    }

    private Map<String, Object> bookingBody(long equipmentId) {
        return Map.of(
                "equipment_id", equipmentId,
                "start_time", start(),
                "end_time", end(),
                "purpose", "集成测试预约",
                "attendees", 1);
    }

    private long createBooking(long equipmentId, String token) throws Exception {
        String body = jsonPost("/api/bookings", bookingBody(equipmentId), token)
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).get("id").asLong();
    }

    @Test
    void createsPendingBookingForApprovalEquipment() throws Exception {
        jsonPost("/api/bookings", bookingBody(1), studentToken())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("pending"))
                .andExpect(jsonPath("$.user_name").value("测试学生"))
                .andExpect(jsonPath("$.equipment_code").value("EQ-T001"));
    }

    @Test
    void autoApprovesBookingForNoApprovalEquipment() throws Exception {
        jsonPost("/api/bookings", bookingBody(2), studentToken())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("approved"));
    }

    @Test
    void rejectsOverlappingBookingWith409() throws Exception {
        createBooking(1, studentToken());
        jsonPost("/api/bookings", bookingBody(1), teacherToken())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").isNotEmpty());
    }

    @Test
    void rejectsPastTimeBooking() throws Exception {
        String past = LocalDateTime.now().minusHours(2).withSecond(0).withNano(0).toString();
        String pastEnd = LocalDateTime.now().minusHours(1).withSecond(0).withNano(0).toString();
        jsonPost("/api/bookings", Map.of(
                "equipment_id", 1, "start_time", past, "end_time", pastEnd,
                "purpose", "过去时间", "attendees", 1), studentToken())
                .andExpect(status().isBadRequest());
    }

    @Test
    void adminApprovesPendingBooking() throws Exception {
        long id = createBooking(1, studentToken());
        jsonPost("/api/bookings/" + id + "/approve", Map.of("remark", "通过"), adminToken())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("approved"))
                .andExpect(jsonPath("$.approve_remark").value("通过"));
    }

    @Test
    void adminRejectsPendingBooking() throws Exception {
        long id = createBooking(1, studentToken());
        jsonPost("/api/bookings/" + id + "/reject", Map.of("reason", "时间冲突"), adminToken())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("rejected"))
                .andExpect(jsonPath("$.reject_reason").value("时间冲突"));
    }

    @Test
    void ownerCanCancelBooking() throws Exception {
        long id = createBooking(1, studentToken());
        jsonPost("/api/bookings/" + id + "/cancel", studentToken())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("cancelled"));
    }

    @Test
    void otherUserCannotCancelBooking() throws Exception {
        long id = createBooking(1, studentToken());
        jsonPost("/api/bookings/" + id + "/cancel", teacherToken())
                .andExpect(status().isForbidden());
    }

    @Test
    void checkinBeforeWindowIsRejected() throws Exception {
        long id = createBooking(1, studentToken());
        jsonPost("/api/bookings/" + id + "/approve", Map.of("remark", "通过"), adminToken())
                .andExpect(status().isOk());
        jsonPost("/api/bookings/" + id + "/checkin", studentToken())
                .andExpect(status().isBadRequest());
    }

    @Test
    void checkoutAfterCheckinCompletesBooking() throws Exception {
        long id = createBooking(1, studentToken());
        jdbcTemplate.update("UPDATE bookings SET status='checked_in', checkin_at=NOW(), approver_id=1 WHERE id=?", id);
        jsonPost("/api/bookings/" + id + "/checkout", studentToken())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("completed"));
    }

    @Test
    void waitlistPromotesAfterBookingCancelled() throws Exception {
        long id = createBooking(1, studentToken());
        jsonPost("/api/bookings/" + id + "/approve", Map.of("remark", "通过"), adminToken())
                .andExpect(status().isOk());

        jsonPost("/api/waitlist", bookingBody(1), teacherToken())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("waiting"));

        jsonPost("/api/bookings/" + id + "/cancel", studentToken())
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/waitlist/my").header("Authorization", "Bearer " + teacherToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("converted"))
                .andExpect(jsonPath("$[0].promoted_booking_no").isNotEmpty());
    }

    @Test
    void adminListsAllBookingsAndPendingCount() throws Exception {
        createBooking(1, studentToken());
        mockMvc.perform(get("/api/bookings")
                        .param("page_size", "10")
                        .header("Authorization", "Bearer " + adminToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1));
        mockMvc.perform(get("/api/bookings/pending-count")
                        .header("Authorization", "Bearer " + adminToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(1));
    }

    @Test
    void availabilityReturnsHourlySlots() throws Exception {
        String day = LocalDate.now().plusDays(1).toString();
        String body = mockMvc.perform(get("/api/equipment/1/availability")
                        .param("date", day)
                        .header("Authorization", "Bearer " + studentToken()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        var slots = objectMapper.readTree(body).get("slots");
        assertThat(slots.size()).isGreaterThan(0);
        assertThat(slots.get(0).has("start")).isTrue();
        assertThat(slots.get(0).has("available")).isTrue();
    }

    @Test
    void calendarReturnsArrayForValidMonth() throws Exception {
        String month = LocalDate.now().plusDays(1).toString().substring(0, 7);
        mockMvc.perform(get("/api/bookings/calendar").param("month", month)
                        .header("Authorization", "Bearer " + studentToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
    }
}
