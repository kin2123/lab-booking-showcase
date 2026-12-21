package com.lab.reservation.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lab.reservation.entity.Waitlist;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface WaitlistMapper extends BaseMapper<Waitlist> {

    /**
     * 取与目标时段重叠的候补队列，按先来后到排序并加行锁。
     * LIMIT 限制单次转正扫描量：没有上限时，一个热门设备的上百条候补会在「持设备行锁」的
     * 事务里被逐条处理（每条还要查冲突、建单、发通知），足以让同设备的所有预约请求排队超时。
     */
    @Select("""
            SELECT * FROM waitlists
            WHERE equipment_id = #{equipmentId}
              AND status = 'waiting'
              AND start_time < #{end}
              AND end_time > #{start}
            ORDER BY created_at ASC, id ASC
            LIMIT 20
            FOR UPDATE
            """)
    List<Waitlist> findCandidatesForUpdate(@Param("equipmentId") Long equipmentId,
                                           @Param("start") LocalDateTime start,
                                           @Param("end") LocalDateTime end);

    @Update("""
            UPDATE waitlists SET status = 'cancelled', updated_at = NOW()
            WHERE id = #{id} AND user_id = #{userId} AND status = 'waiting'
            """)
    int cancelWaiting(@Param("id") Long id, @Param("userId") Long userId);

    @Update("""
            UPDATE waitlists SET status = 'expired', notified_at = #{notifiedAt}, updated_at = NOW()
            WHERE id = #{id} AND status = 'waiting'
            """)
    int expireWaiting(@Param("id") Long id, @Param("notifiedAt") LocalDateTime notifiedAt);
}
