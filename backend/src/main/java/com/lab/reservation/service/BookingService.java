package com.lab.reservation.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lab.reservation.common.ApiException;
import com.lab.reservation.common.PageResponse;
import com.lab.reservation.dto.BusinessDtos.ApproveRequest;
import com.lab.reservation.dto.BusinessDtos.AvailabilityDto;
import com.lab.reservation.dto.BusinessDtos.BookingCreateRequest;
import com.lab.reservation.dto.BusinessDtos.BookingDto;
import com.lab.reservation.dto.BusinessDtos.RejectRequest;
import com.lab.reservation.dto.BusinessDtos.SlotDto;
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
import org.springframework.util.StringUtils;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class BookingService {

    private static final Set<String> ACTIVE_STATUSES = Set.of("pending", "approved", "checked_in");
    private static final Map<String, Integer> ROLE_HOUR_LIMIT = Map.of("student", 4, "teacher", 8, "admin", 12);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final BookingMapper bookingMapper;
    private final EquipmentMapper equipmentMapper;
    private final LabMapper labMapper;
    private final UserMapper userMapper;
    private final WaitlistMapper waitlistMapper;
    private final NotificationService notificationService;

    public void syncStatuses() {
        LocalDateTime now = LocalDateTime.now();
        bookingMapper.expirePastBookings(now);
        bookingMapper.completeOverdueBookings(now);
    }

    @Transactional
    public BookingDto create(User user, BookingCreateRequest request) {
        Equipment equipment = equipmentMapper.selectByIdForUpdate(request.equipmentId());
        if (equipment == null) {
            throw ApiException.notFound("设备不存在");
        }
        Lab lab = labMapper.selectById(equipment.getLabId());
        LocalDateTime start = normalize(request.startTime());
        LocalDateTime end = normalize(request.endTime());
        validateSlotRules(user, equipment, lab, start, end, request.attendees());

        Booking conflict = bookingMapper.findConflictForUpdate(equipment.getId(), start, end);
        if (conflict != null) {
            throw ApiException.conflict("该时段已被预约（" + hhmm(conflict.getStartTime())
                    + "-" + hhmm(conflict.getEndTime()) + "），请选择其他时段");
        }

        boolean approval = !Boolean.FALSE.equals(equipment.getRequiresApproval());
        Booking booking = new Booking();
        booking.setBookingNo(buildBookingNo());
        booking.setUserId(user.getId());
        booking.setEquipmentId(equipment.getId());
        booking.setLabId(equipment.getLabId());
        booking.setStartTime(start);
        booking.setEndTime(end);
        booking.setPurpose(request.purpose());
        booking.setAttendees(request.attendees());
        booking.setStatus(approval ? "pending" : "approved");
        booking.setApprovedAt(approval ? null : LocalDateTime.now());
        bookingMapper.insert(booking);

        if (approval) {
            notificationService.notifyAdmins("新的设备预约待审批",
                    user.getRealName() + " 申请预约 " + equipment.getName()
                            + "（" + monthDay(start) + " " + hhmm(start) + "-" + hhmm(end) + "），请及时处理。",
                    booking.getId());
            notificationService.send(user.getId(), "预约申请已提交",
                    "预约单 " + booking.getBookingNo() + " 已提交，等待管理员审批。", "booking", booking.getId());
        } else {
            notificationService.send(user.getId(), "预约成功",
                    "预约单 " + booking.getBookingNo() + " 已自动通过，请按时使用设备。", "booking", booking.getId());
        }
        return toDto(booking);
    }

    public PageResponse<BookingDto> myBookings(User user, String status, int pageNo, int pageSize) {
        syncStatuses();
        LambdaQueryWrapper<Booking> wrapper = Wrappers.<Booking>lambdaQuery().eq(Booking::getUserId, user.getId());
        if (StringUtils.hasText(status)) {
            wrapper.eq(Booking::getStatus, status);
        }
        wrapper.orderByDesc(Booking::getStartTime);
        Page<Booking> page = bookingMapper.selectPage(new Page<>(pageNo, pageSize), wrapper);
        return new PageResponse<>(page.getTotal(), page.getRecords().stream().map(this::toDto).toList());
    }

    public long pendingCount() {
        syncStatuses();
        return bookingMapper.selectCount(Wrappers.<Booking>lambdaQuery().eq(Booking::getStatus, "pending"));
    }

    public List<BookingDto> upcoming(User user) {
        syncStatuses();
        LambdaQueryWrapper<Booking> wrapper = Wrappers.<Booking>lambdaQuery()
                .in(Booking::getStatus, "approved", "checked_in")
                .ge(Booking::getEndTime, LocalDateTime.now());
        if (!"admin".equals(user.getRole())) {
            wrapper.eq(Booking::getUserId, user.getId());
        }
        wrapper.orderByAsc(Booking::getStartTime).last("LIMIT 6");
        return bookingMapper.selectList(wrapper).stream().map(this::toDto).toList();
    }

    public List<BookingDto> calendar(User user, String month) {
        syncStatuses();
        YearMonth yearMonth;
        try {
            yearMonth = YearMonth.parse(month);
        } catch (DateTimeParseException exception) {
            throw ApiException.badRequest("月份格式不正确，应为 YYYY-MM");
        }
        LocalDateTime start = yearMonth.atDay(1).atStartOfDay();
        LocalDateTime end = yearMonth.plusMonths(1).atDay(1).atStartOfDay();
        LambdaQueryWrapper<Booking> wrapper = Wrappers.<Booking>lambdaQuery()
                .ge(Booking::getStartTime, start).lt(Booking::getStartTime, end);
        if (!"admin".equals(user.getRole())) {
            wrapper.eq(Booking::getUserId, user.getId());
        }
        wrapper.orderByAsc(Booking::getStartTime);
        return bookingMapper.selectList(wrapper).stream().map(this::toDto).toList();
    }

    public PageResponse<BookingDto> all(String status, String keyword, LocalDate date, int pageNo, int pageSize) {
        syncStatuses();
        LambdaQueryWrapper<Booking> wrapper = Wrappers.lambdaQuery();
        if (StringUtils.hasText(status)) {
            wrapper.eq(Booking::getStatus, status);
        }
        if (date != null) {
            wrapper.apply("DATE(start_time) = {0}", date);
        }
        if (StringUtils.hasText(keyword)) {
            List<Long> userIds = userMapper.selectList(Wrappers.<User>lambdaQuery()
                            .like(User::getRealName, keyword))
                    .stream().map(User::getId).toList();
            wrapper.and(w -> {
                w.like(Booking::getBookingNo, keyword).or().like(Booking::getPurpose, keyword);
                if (!userIds.isEmpty()) {
                    w.or().in(Booking::getUserId, userIds);
                }
            });
        }
        wrapper.orderByDesc(Booking::getCreatedAt);
        Page<Booking> page = bookingMapper.selectPage(new Page<>(pageNo, pageSize), wrapper);
        return new PageResponse<>(page.getTotal(), page.getRecords().stream().map(this::toDto).toList());
    }

    @Transactional
    public BookingDto approve(Long bookingId, ApproveRequest request, User admin) {
        Booking booking = requireBookingForUpdate(bookingId);
        if (!"pending".equals(booking.getStatus())) {
            throw ApiException.badRequest("只有待审批的预约可以审批");
        }
        if (!booking.getEndTime().isAfter(LocalDateTime.now())) {
            throw ApiException.badRequest("预约使用时间已结束，无法通过审批");
        }
        Equipment equipment = equipmentMapper.selectById(booking.getEquipmentId());
        Lab lab = labMapper.selectById(booking.getLabId());
        if (equipment == null || !"available".equals(equipment.getStatus())) {
            throw ApiException.badRequest("设备当前不可用，无法通过审批");
        }
        if (lab == null || !"open".equals(lab.getStatus())) {
            throw ApiException.badRequest("实验室当前未开放，无法通过审批");
        }
        Booking conflict = bookingMapper.findConflictExcludingForUpdate(
                booking.getEquipmentId(), booking.getStartTime(), booking.getEndTime(), booking.getId());
        if (conflict != null) {
            throw ApiException.conflict("该时段已被其他有效预约占用，无法通过审批");
        }
        booking.setStatus("approved");
        booking.setApproverId(admin.getId());
        booking.setApprovedAt(LocalDateTime.now());
        booking.setApproveRemark(request.remark());
        bookingMapper.updateById(booking);
        notificationService.send(booking.getUserId(), "预约审批通过",
                "预约单 " + booking.getBookingNo() + "（" + equipment.getName() + "）已通过审批，请按时到场。",
                "booking", booking.getId());
        return toDto(booking);
    }

    @Transactional
    public BookingDto reject(Long bookingId, RejectRequest request, User admin) {
        Booking booking = lockBookingWithEquipment(bookingId);
        if (!"pending".equals(booking.getStatus())) {
            throw ApiException.badRequest("只有待审批的预约可以驳回");
        }
        booking.setStatus("rejected");
        booking.setApproverId(admin.getId());
        booking.setApprovedAt(LocalDateTime.now());
        booking.setRejectReason(request.reason());
        bookingMapper.updateById(booking);
        notificationService.send(booking.getUserId(), "预约审批未通过",
                "预约单 " + booking.getBookingNo() + " 未通过审批，原因：" + request.reason(),
                "booking", booking.getId());
        promoteWaitlist(booking.getEquipmentId(), booking.getStartTime(), booking.getEndTime());
        return toDto(booking);
    }

    @Transactional
    public BookingDto cancel(Long bookingId, User user) {
        Booking booking = lockBookingWithEquipment(bookingId);
        if (!"admin".equals(user.getRole()) && !booking.getUserId().equals(user.getId())) {
            throw ApiException.forbidden("无权操作该预约");
        }
        if (!"pending".equals(booking.getStatus()) && !"approved".equals(booking.getStatus())) {
            throw ApiException.badRequest("当前状态的预约不能取消");
        }
        booking.setStatus("cancelled");
        bookingMapper.updateById(booking);
        if ("admin".equals(user.getRole()) && !booking.getUserId().equals(user.getId())) {
            notificationService.send(booking.getUserId(), "预约已被取消",
                    "预约单 " + booking.getBookingNo() + " 已被管理员取消。", "booking", booking.getId());
        } else {
            User applicant = userMapper.selectById(booking.getUserId());
            notificationService.notifyAdmins("用户取消预约",
                    (applicant == null ? "用户" : applicant.getRealName()) + " 取消了预约单 " + booking.getBookingNo() + "。",
                    booking.getId());
        }
        promoteWaitlist(booking.getEquipmentId(), booking.getStartTime(), booking.getEndTime());
        return toDto(booking);
    }

    @Transactional
    public BookingDto checkin(Long bookingId, User user) {
        Booking booking = requireBookingForUpdate(bookingId);
        if (!"admin".equals(user.getRole()) && !booking.getUserId().equals(user.getId())) {
            throw ApiException.forbidden("无权操作该预约");
        }
        if (!"approved".equals(booking.getStatus())) {
            throw ApiException.badRequest("只有已批准的预约可以签到");
        }
        Equipment equipment = equipmentMapper.selectById(booking.getEquipmentId());
        Lab lab = labMapper.selectById(booking.getLabId());
        if (equipment == null || !"available".equals(equipment.getStatus())) {
            throw ApiException.badRequest("设备当前不可用，无法签到");
        }
        if (lab == null || !"open".equals(lab.getStatus())) {
            throw ApiException.badRequest("实验室当前未开放，无法签到");
        }
        LocalDateTime now = LocalDateTime.now();
        if (now.isBefore(booking.getStartTime().minusMinutes(30))) {
            throw ApiException.badRequest("距开始时间超过 30 分钟，暂不能签到");
        }
        if (now.isAfter(booking.getEndTime())) {
            throw ApiException.badRequest("预约已结束，无法签到");
        }
        booking.setStatus("checked_in");
        booking.setCheckinAt(now);
        bookingMapper.updateById(booking);
        return toDto(booking);
    }

    @Transactional
    public BookingDto checkout(Long bookingId, User user) {
        Booking booking = requireBookingForUpdate(bookingId);
        if (!"admin".equals(user.getRole()) && !booking.getUserId().equals(user.getId())) {
            throw ApiException.forbidden("无权操作该预约");
        }
        if (!"checked_in".equals(booking.getStatus())) {
            throw ApiException.badRequest("请先签到再签退");
        }
        booking.setStatus("completed");
        booking.setCheckoutAt(LocalDateTime.now());
        bookingMapper.updateById(booking);
        return toDto(booking);
    }

    public int[] handleLabUnavailable(Lab lab, String reason) {
        LocalDateTime now = LocalDateTime.now();
        List<Booking> bookings = bookingMapper.selectList(Wrappers.<Booking>lambdaQuery()
                .eq(Booking::getLabId, lab.getId())
                .in(Booking::getStatus, "pending", "approved")
                .ge(Booking::getEndTime, now));
        for (Booking booking : bookings) {
            booking.setStatus("cancelled");
            bookingMapper.updateById(booking);
            notificationService.send(booking.getUserId(), "实验室暂停开放",
                    "预约单 " + booking.getBookingNo() + " 因" + reason + "已取消，请重新选择实验室。",
                    "booking", booking.getId());
        }
        List<Waitlist> waitlists = waitlistMapper.selectList(Wrappers.<Waitlist>lambdaQuery()
                .eq(Waitlist::getLabId, lab.getId())
                .eq(Waitlist::getStatus, "waiting")
                .ge(Waitlist::getEndTime, now));
        for (Waitlist entry : waitlists) {
            if (waitlistMapper.expireWaiting(entry.getId(), now) > 0) {
                notificationService.send(entry.getUserId(), "候补已关闭",
                        "您候补的设备因" + reason + "已关闭，请重新选择设备。", "waitlist", entry.getId());
            }
        }
        return new int[]{bookings.size(), waitlists.size()};
    }

    public int[] handleEquipmentUnavailable(Equipment equipment, String reason) {
        LocalDateTime now = LocalDateTime.now();
        List<Booking> bookings = bookingMapper.selectList(Wrappers.<Booking>lambdaQuery()
                .eq(Booking::getEquipmentId, equipment.getId())
                .in(Booking::getStatus, "pending", "approved")
                .ge(Booking::getEndTime, now));
        for (Booking booking : bookings) {
            booking.setStatus("cancelled");
            bookingMapper.updateById(booking);
            notificationService.send(booking.getUserId(), "设备暂停使用",
                    "预约单 " + booking.getBookingNo() + "（" + equipment.getName() + "）因" + reason
                            + "已取消，请重新选择设备。", "booking", booking.getId());
        }
        List<Waitlist> waitlists = waitlistMapper.selectList(Wrappers.<Waitlist>lambdaQuery()
                .eq(Waitlist::getEquipmentId, equipment.getId())
                .eq(Waitlist::getStatus, "waiting")
                .ge(Waitlist::getEndTime, now));
        for (Waitlist entry : waitlists) {
            if (waitlistMapper.expireWaiting(entry.getId(), now) > 0) {
                notificationService.send(entry.getUserId(), "候补已关闭",
                        "您候补的 " + equipment.getName() + " 因" + reason + "已关闭，请重新选择设备。",
                        "waitlist", entry.getId());
            }
        }
        List<Booking> inUse = bookingMapper.selectList(Wrappers.<Booking>lambdaQuery()
                .eq(Booking::getEquipmentId, equipment.getId())
                .eq(Booking::getStatus, "checked_in"));
        for (Booking booking : inUse) {
            notificationService.send(booking.getUserId(), "设备状态变更提醒",
                    "设备 " + equipment.getName() + " 已" + reason + "，请尽快结束使用并签退。",
                    "booking", booking.getId());
        }
        return new int[]{bookings.size(), waitlists.size()};
    }

    public AvailabilityDto availability(Long equipmentId, LocalDate day) {
        Equipment equipment = equipmentMapper.selectById(equipmentId);
        if (equipment == null) {
            throw ApiException.notFound("设备不存在");
        }
        Lab lab = labMapper.selectById(equipment.getLabId());
        if (lab == null) {
            // 设备引用了不存在的实验室（历史脏数据/误删），这里给出明确错误，
            // 而不是让下面 lab.getOpenTime() 抛 NPE 变成 500。
            throw ApiException.notFound("设备所属实验室不存在");
        }
        LocalDateTime dayStart = day.atStartOfDay();
        LocalDateTime dayEnd = day.plusDays(1).atStartOfDay();
        List<Booking> bookings = bookingMapper.selectList(Wrappers.<Booking>lambdaQuery()
                .eq(Booking::getEquipmentId, equipmentId)
                .in(Booking::getStatus, ACTIVE_STATUSES)
                .lt(Booking::getStartTime, dayEnd)
                .gt(Booking::getEndTime, dayStart));

        List<SlotDto> slots = new ArrayList<>();
        LocalDateTime cursor = LocalDateTime.of(day, lab.getOpenTime());
        LocalDateTime closing = LocalDateTime.of(day, lab.getCloseTime());
        LocalDateTime now = LocalDateTime.now();
        while (cursor.isBefore(closing)) {
            LocalDateTime slotEnd = cursor.plusHours(1).isAfter(closing) ? closing : cursor.plusHours(1);
            boolean available = true;
            String reason = "";
            if (!slotEnd.isAfter(now)) {
                available = false;
                reason = "已过时段";
            } else if (!"open".equals(lab.getStatus())) {
                available = false;
                reason = "实验室已关闭";
            } else if (!"available".equals(equipment.getStatus())) {
                available = false;
                reason = "设备维护中";
            } else {
                for (Booking booking : bookings) {
                    if (booking.getStartTime().isBefore(slotEnd) && booking.getEndTime().isAfter(cursor)) {
                        available = false;
                        reason = "已被预约";
                        break;
                    }
                }
            }
            slots.add(new SlotDto(cursor, slotEnd, available, reason));
            cursor = slotEnd;
        }
        return new AvailabilityDto(equipment.getId(), day, lab.getOpenTime(), lab.getCloseTime(), slots);
    }

    @Transactional
    public void promoteWaitlist(Long equipmentId, LocalDateTime freedStart, LocalDateTime freedEnd) {
        Equipment equipment = equipmentMapper.selectByIdForUpdate(equipmentId);
        if (equipment == null || !"available".equals(equipment.getStatus())) {
            return;
        }
        Lab lab = labMapper.selectById(equipment.getLabId());
        if (lab == null || !"open".equals(lab.getStatus())) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        List<Waitlist> candidates = waitlistMapper.findCandidatesForUpdate(equipmentId, freedStart, freedEnd);
        for (Waitlist entry : candidates) {
            if (!entry.getStartTime().isAfter(now)) {
                if (waitlistMapper.expireWaiting(entry.getId(), now) > 0) {
                    notificationService.send(entry.getUserId(), "候补已过期",
                            "您候补的 " + equipment.getName() + " 已过使用时间，候补自动关闭。",
                            "waitlist", entry.getId());
                }
                continue;
            }
            Booking conflict = bookingMapper.findConflictForUpdate(
                    equipmentId, entry.getStartTime(), entry.getEndTime());
            if (conflict != null) {
                continue;
            }
            boolean approval = !Boolean.FALSE.equals(equipment.getRequiresApproval());
            Booking booking = new Booking();
            booking.setBookingNo(buildBookingNo());
            booking.setUserId(entry.getUserId());
            booking.setEquipmentId(equipmentId);
            booking.setLabId(entry.getLabId());
            booking.setStartTime(entry.getStartTime());
            booking.setEndTime(entry.getEndTime());
            booking.setPurpose(entry.getPurpose());
            booking.setAttendees(entry.getAttendees());
            booking.setStatus(approval ? "pending" : "approved");
            booking.setApprovedAt(approval ? null : now);
            bookingMapper.insert(booking);

            entry.setStatus("converted");
            entry.setPromotedBookingId(booking.getId());
            entry.setNotifiedAt(now);
            waitlistMapper.updateById(entry);

            if (approval) {
                User applicant = userMapper.selectById(entry.getUserId());
                String applicantName = applicant == null
                        ? "用户" + entry.getUserId()
                        : (StringUtils.hasText(applicant.getRealName())
                                ? applicant.getRealName() : applicant.getUsername());
                notificationService.send(entry.getUserId(), "候补转正成功",
                        "候补设备 " + equipment.getName() + " 已为您生成预约单 " + booking.getBookingNo()
                                + "，等待管理员审批。", "booking", booking.getId());
                notificationService.notifyAdmins("新的设备预约待审批",
                        "候补用户 " + applicantName + " 的候补已自动转正为预约单 " + booking.getBookingNo()
                                + "，请及时处理。",
                        booking.getId());
            } else {
                notificationService.send(entry.getUserId(), "候补转正成功",
                        "候补设备 " + equipment.getName() + " 已自动通过，预约单 " + booking.getBookingNo()
                                + "，请按时使用。", "booking", booking.getId());
            }
        }
    }

    public BookingDto toDto(Booking booking) {
        User applicant = userMapper.selectById(booking.getUserId());
        Equipment equipment = equipmentMapper.selectById(booking.getEquipmentId());
        Lab lab = labMapper.selectById(booking.getLabId());
        User approver = booking.getApproverId() == null ? null : userMapper.selectById(booking.getApproverId());
        return new BookingDto(
                booking.getId(), booking.getBookingNo(),
                booking.getUserId(), applicant == null ? "" : applicant.getRealName(),
                applicant == null ? "" : applicant.getRole(),
                booking.getEquipmentId(), equipment == null ? "" : equipment.getName(),
                equipment == null ? "" : equipment.getCode(),
                booking.getLabId(), lab == null ? "" : lab.getName(),
                booking.getStartTime(), booking.getEndTime(), booking.getPurpose(), booking.getAttendees(),
                booking.getStatus(), approver == null ? null : approver.getRealName(),
                booking.getApprovedAt(), booking.getApproveRemark(), booking.getRejectReason(),
                booking.getCheckinAt(), booking.getCheckoutAt(), booking.getCreatedAt());
    }

    public ValidatedSlot validateSlotForWaitlist(User user, Long equipmentId,
                                                 LocalDateTime startInput, LocalDateTime endInput, int attendees) {
        Equipment equipment = equipmentMapper.selectByIdForUpdate(equipmentId);
        if (equipment == null) {
            throw ApiException.notFound("设备不存在");
        }
        Lab lab = labMapper.selectById(equipment.getLabId());
        LocalDateTime start = normalize(startInput);
        LocalDateTime end = normalize(endInput);
        validateSlotRules(user, equipment, lab, start, end, attendees);
        return new ValidatedSlot(equipment, lab, start, end);
    }

    public record ValidatedSlot(Equipment equipment, Lab lab, LocalDateTime start, LocalDateTime end) {
    }

    private Booking lockBookingWithEquipment(Long id) {
        Booking snapshot = bookingMapper.selectById(id);
        if (snapshot == null) {
            throw ApiException.notFound("预约记录不存在");
        }
        if (equipmentMapper.selectByIdForUpdate(snapshot.getEquipmentId()) == null) {
            throw ApiException.notFound("设备不存在");
        }
        return requireBookingForUpdate(id);
    }

    private Booking requireBookingForUpdate(Long id) {
        Booking booking = bookingMapper.selectByIdForUpdate(id);
        if (booking == null) {
            throw ApiException.notFound("预约记录不存在");
        }
        return booking;
    }

    private void validateSlotRules(User user, Equipment equipment, Lab lab,
                                   LocalDateTime start, LocalDateTime end, int attendees) {
        if (!"available".equals(equipment.getStatus())) {
            throw ApiException.badRequest("该设备当前不可预约");
        }
        if (lab == null || !"open".equals(lab.getStatus())) {
            throw ApiException.badRequest("所属实验室未开放");
        }
        if (!start.isBefore(end)) {
            throw ApiException.badRequest("结束时间必须晚于开始时间");
        }
        LocalDateTime now = LocalDateTime.now();
        if (start.isBefore(now.minusMinutes(5))) {
            throw ApiException.badRequest("不能预约过去的时间段");
        }
        if (!start.toLocalDate().equals(end.toLocalDate())) {
            throw ApiException.badRequest("单次预约不能跨天");
        }
        if (start.toLocalDate().isAfter(now.toLocalDate().plusDays(equipment.getAdvanceDays()))) {
            throw ApiException.badRequest("最多可提前 " + equipment.getAdvanceDays() + " 天预约");
        }
        if (start.toLocalTime().isBefore(lab.getOpenTime()) || end.toLocalTime().isAfter(lab.getCloseTime())) {
            throw ApiException.badRequest("预约时间需在实验室开放时间 "
                    + lab.getOpenTime() + "-" + lab.getCloseTime() + " 内");
        }
        double hours = Duration.between(start, end).toMinutes() / 60.0;
        int limit = Math.min(equipment.getMaxHours(), ROLE_HOUR_LIMIT.getOrDefault(user.getRole(), 4));
        if (hours > limit) {
            throw ApiException.badRequest("单次预约时长不能超过 " + limit + " 小时");
        }
        if (hours < 0.5) {
            throw ApiException.badRequest("单次预约时长不能少于 0.5 小时");
        }
        if (attendees > lab.getCapacity()) {
            throw ApiException.badRequest("使用人数不能超过实验室容量 " + lab.getCapacity() + " 人");
        }
    }

    private LocalDateTime normalize(LocalDateTime value) {
        return value.withSecond(0).withNano(0);
    }

    private String buildBookingNo() {
        LocalDateTime now = LocalDateTime.now();
        return "B" + now.format(DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS"))
                + String.format("%06d", RANDOM.nextInt(1_000_000));
    }

    private String hhmm(LocalDateTime time) {
        return time.format(DateTimeFormatter.ofPattern("HH:mm"));
    }

    private String monthDay(LocalDateTime time) {
        return time.format(DateTimeFormatter.ofPattern("MM-dd"));
    }
}
