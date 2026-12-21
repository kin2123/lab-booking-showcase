package com.lab.reservation;

import com.lab.reservation.common.ApiException;
import com.lab.reservation.entity.Waitlist;
import com.lab.reservation.mapper.UserMapper;
import com.lab.reservation.mapper.WaitlistMapper;
import com.lab.reservation.service.WaitlistService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doReturn;

class WaitlistCancelRaceTest extends IntegrationTestBase {

    @MockitoSpyBean
    private WaitlistMapper waitlistMapper;

    @Autowired
    private WaitlistService waitlistService;

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void cancelDoesNotOverwriteConvertedWaitlistWhenPromotionWins() {
        long id = insertWaitlist("converted");
        Waitlist converted = waitlistMapper.selectById(id);
        Waitlist stale = new Waitlist();
        stale.setId(id);
        stale.setUserId(3L);
        stale.setStatus("waiting");
        doReturn(stale).doReturn(converted).when(waitlistMapper).selectById(id);

        assertThatThrownBy(() -> waitlistService.cancel(id, userMapper.selectById(3L)))
                .isInstanceOf(ApiException.class)
                .hasMessage("只有候补中的记录可以取消");

        assertThat(waitlistStatus(id)).isEqualTo("converted");
    }

    @Test
    void cancelMarksWaitingRecordAsCancelled() {
        long id = insertWaitlist("waiting");

        waitlistService.cancel(id, userMapper.selectById(3L));

        assertThat(waitlistStatus(id)).isEqualTo("cancelled");
    }

    private long insertWaitlist(String status) {
        LocalDateTime start = LocalDateTime.now().plusDays(1).withHour(10).withMinute(0)
                .withSecond(0).withNano(0);
        jdbcTemplate.update("""
                INSERT INTO waitlists (user_id, equipment_id, lab_id, start_time, end_time,
                    purpose, attendees, status)
                VALUES (3, 1, 2, ?, ?, '候补取消竞态测试', 1, ?)
                """, start, start.plusHours(1), status);
        return jdbcTemplate.queryForObject(
                "SELECT id FROM waitlists WHERE purpose = '候补取消竞态测试'", Long.class);
    }

    private String waitlistStatus(long id) {
        return jdbcTemplate.queryForObject("SELECT status FROM waitlists WHERE id = ?", String.class, id);
    }
}
