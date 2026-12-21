package com.lab.reservation.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.lab.reservation.dto.BusinessDtos.BookingDto;
import com.lab.reservation.entity.Booking;
import com.lab.reservation.entity.Category;
import com.lab.reservation.entity.Equipment;
import com.lab.reservation.entity.KbDocument;
import com.lab.reservation.entity.Lab;
import com.lab.reservation.entity.User;
import com.lab.reservation.mapper.BookingMapper;
import com.lab.reservation.mapper.CategoryMapper;
import com.lab.reservation.mapper.EquipmentMapper;
import com.lab.reservation.mapper.KbDocumentMapper;
import com.lab.reservation.mapper.LabMapper;
import com.lab.reservation.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class StatsService {

    private static final Map<String, String> STATUS_LABELS = Map.of(
            "pending", "待审批", "approved", "已批准", "rejected", "已驳回",
            "cancelled", "已取消", "checked_in", "使用中", "completed", "已完成", "expired", "已过期");

    private final BookingMapper bookingMapper;
    private final EquipmentMapper equipmentMapper;
    private final LabMapper labMapper;
    private final UserMapper userMapper;
    private final CategoryMapper categoryMapper;
    private final KbDocumentMapper documentMapper;
    private final BookingService bookingService;

    public Map<String, Object> overview(User user) {
        bookingService.syncStatuses();
        LocalDateTime start = LocalDate.now().atStartOfDay();
        LocalDateTime end = start.plusDays(1);
        boolean admin = "admin".equals(user.getRole());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("total_equipment", equipmentMapper.selectCount(null));
        result.put("available_equipment", equipmentMapper.selectCount(
                Wrappers.<Equipment>lambdaQuery().eq(Equipment::getStatus, "available")));
        result.put("maintenance_equipment", equipmentMapper.selectCount(
                Wrappers.<Equipment>lambdaQuery().eq(Equipment::getStatus, "maintenance")));
        result.put("total_labs", labMapper.selectCount(null));
        result.put("total_users", userMapper.selectCount(null));
        result.put("total_documents", documentMapper.selectCount(
                Wrappers.<KbDocument>lambdaQuery().eq(KbDocument::getStatus, "ready")));
        result.put("total_bookings", bookingMapper.selectCount(admin ? null
                : Wrappers.<Booking>lambdaQuery().eq(Booking::getUserId, user.getId())));
        result.put("today_bookings", bookingMapper.selectCount(admin
                ? Wrappers.<Booking>lambdaQuery().ge(Booking::getStartTime, start).lt(Booking::getStartTime, end)
                : Wrappers.<Booking>lambdaQuery().eq(Booking::getUserId, user.getId())
                .ge(Booking::getStartTime, start).lt(Booking::getStartTime, end)));
        result.put("pending_bookings", bookingMapper.selectCount(admin
                ? Wrappers.<Booking>lambdaQuery().eq(Booking::getStatus, "pending")
                : Wrappers.<Booking>lambdaQuery().eq(Booking::getUserId, user.getId())
                .eq(Booking::getStatus, "pending")));
        return result;
    }

    public List<Map<String, Object>> bookingTrend(int days, User user) {
        bookingService.syncStatuses();
        days = Math.max(7, Math.min(days, 60));
        LocalDateTime start = LocalDate.now().minusDays(days - 1L).atStartOfDay();
        List<Booking> rows = bookingMapper.selectList(Wrappers.<Booking>lambdaQuery()
                .ge(Booking::getCreatedAt, start)
                .eq(!"admin".equals(user.getRole()), Booking::getUserId, user.getId()));
        Map<LocalDate, Long> counts = new LinkedHashMap<>();
        for (Booking booking : rows) {
            if (booking.getCreatedAt() != null) {
                counts.merge(booking.getCreatedAt().toLocalDate(), 1L, Long::sum);
            }
        }
        List<Map<String, Object>> result = new ArrayList<>();
        for (int offset = 0; offset < days; offset++) {
            LocalDate day = start.toLocalDate().plusDays(offset);
            result.add(Map.of(
                    "date", day.toString(),
                    "label", day.format(DateTimeFormatter.ofPattern("MM-dd")),
                    "count", counts.getOrDefault(day, 0L)));
        }
        return result;
    }

    public List<Map<String, Object>> equipmentUsage(int days, User user) {
        bookingService.syncStatuses();
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime since = now.minusDays(days);
        List<Booking> rows = bookingMapper.selectList(Wrappers.<Booking>lambdaQuery()
                .isNotNull(Booking::getCheckinAt)
                .le(Booking::getCheckinAt, now)
                .in(Booking::getStatus, "checked_in", "completed")
                .and(w -> w.isNull(Booking::getCheckoutAt).or().ge(Booking::getCheckoutAt, since))
                .eq(!"admin".equals(user.getRole()), Booking::getUserId, user.getId()));
        Map<Long, Double> hours = new LinkedHashMap<>();
        for (Booking booking : rows) {
            LocalDateTime start = booking.getCheckinAt().isBefore(since) ? since : booking.getCheckinAt();
            LocalDateTime end = booking.getCheckoutAt();
            if (end == null) {
                end = booking.getEndTime().isBefore(now) ? booking.getEndTime() : now;
            }
            if (end.isAfter(now)) {
                end = now;
            }
            double value = Duration.between(start, end).toMinutes() / 60.0;
            if (value > 0) {
                hours.merge(booking.getEquipmentId(), value, Double::sum);
            }
        }
        return hours.entrySet().stream()
                .sorted((a, b) -> Double.compare(b.getValue(), a.getValue()))
                .limit(8)
                .map(entry -> {
                    Equipment equipment = equipmentMapper.selectById(entry.getKey());
                    return Map.<String, Object>of(
                            "equipment_id", entry.getKey(),
                            "name", equipment == null ? "" : equipment.getName(),
                            "hours", Math.round(entry.getValue() * 10) / 10.0);
                }).toList();
    }

    public List<Map<String, Object>> statusDistribution(User user) {
        bookingService.syncStatuses();
        QueryWrapper<Booking> wrapper = new QueryWrapper<>();
        wrapper.select("status", "COUNT(*) AS count");
        if (!"admin".equals(user.getRole())) {
            wrapper.eq("user_id", user.getId());
        }
        wrapper.groupBy("status");
        return bookingMapper.selectMaps(wrapper).stream()
                .map(row -> Map.<String, Object>of(
                        "status", row.get("status"),
                        "label", STATUS_LABELS.getOrDefault(String.valueOf(row.get("status")), String.valueOf(row.get("status"))),
                        "count", row.get("count")))
                .toList();
    }

    public List<Map<String, Object>> categoryDistribution() {
        List<Category> categories = categoryMapper.selectList(
                Wrappers.<Category>lambdaQuery().orderByAsc(Category::getSortOrder));
        return categories.stream().map(category -> {
            long count = equipmentMapper.selectCount(
                    Wrappers.<Equipment>lambdaQuery().eq(Equipment::getCategoryId, category.getId()));
            return Map.<String, Object>of("name", category.getName(), "count", count);
        }).sorted((a, b) -> Long.compare((Long) b.get("count"), (Long) a.get("count"))).toList();
    }

    public List<BookingDto> recentBookings(User user) {
        bookingService.syncStatuses();
        var wrapper = Wrappers.<Booking>lambdaQuery();
        if (!"admin".equals(user.getRole())) {
            wrapper.eq(Booking::getUserId, user.getId());
        }
        wrapper.orderByDesc(Booking::getCreatedAt).last("LIMIT 5");
        return bookingMapper.selectList(wrapper).stream().map(bookingService::toDto).toList();
    }
}
