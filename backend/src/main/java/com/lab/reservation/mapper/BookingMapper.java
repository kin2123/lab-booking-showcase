package com.lab.reservation.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lab.reservation.entity.Booking;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;

@Mapper
public interface BookingMapper extends BaseMapper<Booking> {

    @Select("SELECT * FROM bookings WHERE id = #{id} FOR UPDATE")
    Booking selectByIdForUpdate(@Param("id") Long id);

    @Select("""
            SELECT * FROM bookings
            WHERE equipment_id = #{equipmentId}
              AND status IN ('pending','approved','checked_in')
              AND start_time < #{end}
              AND end_time > #{start}
            ORDER BY id ASC LIMIT 1 FOR UPDATE
            """)
    Booking findConflictForUpdate(@Param("equipmentId") Long equipmentId,
                                  @Param("start") LocalDateTime start,
                                  @Param("end") LocalDateTime end);

    @Select("""
            SELECT * FROM bookings
            WHERE equipment_id = #{equipmentId}
              AND status IN ('pending','approved','checked_in')
              AND id <> #{excludeId}
              AND start_time < #{end}
              AND end_time > #{start}
            ORDER BY id ASC LIMIT 1 FOR UPDATE
            """)
    Booking findConflictExcludingForUpdate(@Param("equipmentId") Long equipmentId,
                                           @Param("start") LocalDateTime start,
                                           @Param("end") LocalDateTime end,
                                           @Param("excludeId") Long excludeId);

    @Update("""
            UPDATE bookings SET status = 'expired', updated_at = NOW()
            WHERE status IN ('pending','approved') AND end_time < #{now}
            """)
    int expirePastBookings(@Param("now") LocalDateTime now);

    @Update("""
            UPDATE bookings SET status = 'completed',
                checkout_at = COALESCE(checkout_at, end_time), updated_at = NOW()
            WHERE status = 'checked_in' AND end_time < #{now}
            """)
    int completeOverdueBookings(@Param("now") LocalDateTime now);
}
