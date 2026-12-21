package com.lab.reservation.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.lab.reservation.common.ApiException;
import com.lab.reservation.dto.BusinessDtos.BookingCreateRequest;
import com.lab.reservation.dto.BusinessDtos.WaitlistDto;
import com.lab.reservation.entity.Booking;
import com.lab.reservation.entity.Equipment;
import com.lab.reservation.entity.Lab;
import com.lab.reservation.entity.User;
import com.lab.reservation.entity.Waitlist;
import com.lab.reservation.mapper.BookingMapper;
import com.lab.reservation.mapper.EquipmentMapper;
import com.lab.reservation.mapper.LabMapper;
import com.lab.reservation.mapper.UserMapper;
import com.lab.reservation.mapper.WaitlistMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class WaitlistService {

    private final WaitlistMapper waitlistMapper;
    private final BookingMapper bookingMapper;
    private final EquipmentMapper equipmentMapper;
    private final LabMapper labMapper;
    private final UserMapper userMapper;
    private final BookingService bookingService;
    private final NotificationService notificationService;

    @Transactional
    public WaitlistDto create(User user, BookingCreateRequest request) {
        BookingService.ValidatedSlot slot = bookingService.validateSlotForWaitlist(
                user, request.equipmentId(), request.startTime(), request.endTime(), request.attendees());

        Booking conflict = bookingMapper.findConflictForUpdate(
                slot.equipment().getId(), slot.start(), slot.end());
        if (conflict == null) {
            throw ApiException.badRequest("该时段当前可预约，请直接提交预约");
        }
        Booking own = bookingMapper.selectOne(Wrappers.<Booking>lambdaQuery()
                .eq(Booking::getUserId, user.getId())
                .eq(Booking::getEquipmentId, slot.equipment().getId())
                .in(Booking::getStatus, "pending", "approved", "checked_in")
                .lt(Booking::getStartTime, slot.end())
                .gt(Booking::getEndTime, slot.start())
                .last("LIMIT 1"));
        if (own != null) {
            throw ApiException.badRequest("您已有该时段的预约，无需加入候补");
        }
        Waitlist duplicate = waitlistMapper.selectOne(Wrappers.<Waitlist>lambdaQuery()
                .eq(Waitlist::getUserId, user.getId())
                .eq(Waitlist::getEquipmentId, slot.equipment().getId())
                .eq(Waitlist::getStatus, "waiting")
                .lt(Waitlist::getStartTime, slot.end())
                .gt(Waitlist::getEndTime, slot.start())
                .last("LIMIT 1"));
        if (duplicate != null) {
            throw ApiException.conflict("您已提交该时段的候补申请，请勿重复提交");
        }

        Waitlist entry = new Waitlist();
        entry.setUserId(user.getId());
        entry.setEquipmentId(slot.equipment().getId());
        entry.setLabId(slot.equipment().getLabId());
        entry.setStartTime(slot.start());
        entry.setEndTime(slot.end());
        entry.setPurpose(request.purpose());
        entry.setAttendees(request.attendees());
        entry.setStatus("waiting");
        waitlistMapper.insert(entry);
        notificationService.send(user.getId(), "已加入候补队列",
                "您已申请候补 " + slot.equipment().getName() + "（" + slot.start().toLocalTime()
                        + "-" + slot.end().toLocalTime().withSecond(0) + "），空位释放后将自动为您创建预约并通知。",
                "waitlist", entry.getId());
        return toDto(entry);
    }

    @Transactional
    public List<WaitlistDto> my(User user) {
        LocalDateTime now = LocalDateTime.now();
        List<Waitlist> expired = waitlistMapper.selectList(Wrappers.<Waitlist>lambdaQuery()
                .eq(Waitlist::getUserId, user.getId())
                .eq(Waitlist::getStatus, "waiting")
                .le(Waitlist::getEndTime, now));
        for (Waitlist entry : expired) {
            waitlistMapper.expireWaiting(entry.getId(), now);
        }
        return waitlistMapper.selectList(Wrappers.<Waitlist>lambdaQuery()
                        .eq(Waitlist::getUserId, user.getId())
                        .orderByDesc(Waitlist::getCreatedAt).orderByDesc(Waitlist::getId))
                .stream().map(this::toDto).toList();
    }

    @Transactional
    public void cancel(Long id, User user) {
        Waitlist entry = waitlistMapper.selectById(id);
        if (entry == null || !entry.getUserId().equals(user.getId())) {
            throw ApiException.notFound("候补记录不存在");
        }
        if (!"waiting".equals(entry.getStatus())) {
            throw ApiException.badRequest("只有候补中的记录可以取消");
        }
        if (waitlistMapper.cancelWaiting(id, user.getId()) == 0) {
            Waitlist current = waitlistMapper.selectById(id);
            if (current == null || !current.getUserId().equals(user.getId())) {
                throw ApiException.notFound("候补记录不存在");
            }
            throw ApiException.badRequest("只有候补中的记录可以取消");
        }
    }

    public WaitlistDto toDto(Waitlist entry) {
        User applicant = userMapper.selectById(entry.getUserId());
        Equipment equipment = equipmentMapper.selectById(entry.getEquipmentId());
        Lab lab = labMapper.selectById(entry.getLabId());
        Booking promoted = entry.getPromotedBookingId() == null ? null
                : bookingMapper.selectById(entry.getPromotedBookingId());
        return new WaitlistDto(
                entry.getId(), entry.getUserId(), applicant == null ? "" : applicant.getRealName(),
                entry.getEquipmentId(), equipment == null ? "" : equipment.getName(),
                equipment == null ? "" : equipment.getCode(),
                entry.getLabId(), lab == null ? "" : lab.getName(),
                entry.getStartTime(), entry.getEndTime(), entry.getPurpose(), entry.getAttendees(),
                entry.getStatus(), entry.getPromotedBookingId(),
                promoted == null ? null : promoted.getBookingNo(),
                entry.getNotifiedAt(), entry.getCreatedAt());
    }
}
