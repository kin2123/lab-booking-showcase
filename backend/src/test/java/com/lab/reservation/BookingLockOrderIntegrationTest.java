package com.lab.reservation;

import com.lab.reservation.mapper.BookingMapper;
import com.lab.reservation.mapper.EquipmentMapper;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.time.LocalDateTime;
import java.util.Map;

import static org.mockito.Mockito.inOrder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class BookingLockOrderIntegrationTest extends IntegrationTestBase {

    @MockitoSpyBean
    private EquipmentMapper equipmentMapper;

    @MockitoSpyBean
    private BookingMapper bookingMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void cancelLocksEquipmentBeforeBooking() throws Exception {
        long bookingId = insertBooking("B-LOCK-CANCEL", "approved");

        mockMvc.perform(post("/api/bookings/" + bookingId + "/cancel")
                        .header("Authorization", "Bearer " + studentToken()))
                .andExpect(status().isOk());

        assertEquipmentLockedBeforeBooking(bookingId);
    }

    @Test
    void rejectLocksEquipmentBeforeBooking() throws Exception {
        long bookingId = insertBooking("B-LOCK-REJECT", "pending");

        jsonPost("/api/bookings/" + bookingId + "/reject", Map.of("reason", "锁顺序测试"), adminToken())
                .andExpect(status().isOk());

        assertEquipmentLockedBeforeBooking(bookingId);
    }

    private void assertEquipmentLockedBeforeBooking(long bookingId) {
        InOrder order = inOrder(equipmentMapper, bookingMapper);
        order.verify(equipmentMapper).selectByIdForUpdate(1L);
        order.verify(bookingMapper).selectByIdForUpdate(bookingId);
    }

    private long insertBooking(String bookingNo, String bookingStatus) {
        LocalDateTime start = LocalDateTime.now().plusDays(1).withHour(10).withMinute(0)
                .withSecond(0).withNano(0);
        jdbcTemplate.update("""
                INSERT INTO bookings (booking_no, user_id, equipment_id, lab_id, start_time, end_time,
                    purpose, attendees, status)
                VALUES (?, 2, 1, 2, ?, ?, '锁顺序测试', 1, ?)
                """, bookingNo, start, start.plusHours(1), bookingStatus);
        return jdbcTemplate.queryForObject(
                "SELECT id FROM bookings WHERE booking_no = ?", Long.class, bookingNo);
    }
}
