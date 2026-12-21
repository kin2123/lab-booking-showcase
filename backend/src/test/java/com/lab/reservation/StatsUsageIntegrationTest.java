package com.lab.reservation;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDateTime;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class StatsUsageIntegrationTest extends IntegrationTestBase {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void usageCountsCheckinTimeAndSkipsFutureOrOutdatedBookings() throws Exception {
        LocalDateTime now = LocalDateTime.now();
        insertBooking("B-USAGE-DONE-1", 1, 2, "completed",
                now.minusHours(2), now.minusHours(1), now.minusHours(2), now.minusHours(1));
        insertBooking("B-USAGE-ACTIVE", 1, 2, "checked_in",
                now.minusMinutes(30), now.plusMinutes(30), now.minusMinutes(30), null);
        insertBooking("B-USAGE-DONE-2", 2, 1, "completed",
                now.minusHours(2), now.minusMinutes(90), now.minusHours(2), now.minusMinutes(90));
        insertBooking("B-USAGE-FUTURE", 1, 2, "approved",
                now.plusDays(1), now.plusDays(1).plusHours(1), null, null);
        insertBooking("B-USAGE-OLD", 1, 2, "completed",
                now.minusDays(40), now.minusDays(40).plusHours(1),
                now.minusDays(40), now.minusDays(40).plusHours(1));

        mockMvc.perform(get("/api/stats/equipment-usage").param("days", "30")
                        .header("Authorization", "Bearer " + adminToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].equipment_id").value(1))
                .andExpect(jsonPath("$[0].hours").value(1.5))
                .andExpect(jsonPath("$[1].equipment_id").value(2))
                .andExpect(jsonPath("$[1].hours").value(0.5));
    }

    @Test
    void usageClampsCheckinAtWindowStart() throws Exception {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime since = now.minusDays(30);
        insertBooking("B-USAGE-CLAMP", 3, 1, "completed",
                since.minusHours(2), since.plusHours(1), since.minusHours(2), since.plusHours(1));

        mockMvc.perform(get("/api/stats/equipment-usage").param("days", "30")
                        .header("Authorization", "Bearer " + adminToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].hours").value(1.0));
    }

    private void insertBooking(String bookingNo, long equipmentId, long labId, String status,
                               LocalDateTime start, LocalDateTime end,
                               LocalDateTime checkinAt, LocalDateTime checkoutAt) {
        jdbcTemplate.update("""
                INSERT INTO bookings (booking_no, user_id, equipment_id, lab_id, start_time, end_time,
                    purpose, attendees, status, checkin_at, checkout_at)
                VALUES (?, 2, ?, ?, ?, ?, '使用时长测试', 1, ?, ?, ?)
                """, bookingNo, equipmentId, labId, start, end, status, checkinAt, checkoutAt);
    }
}
