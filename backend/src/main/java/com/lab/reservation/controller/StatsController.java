package com.lab.reservation.controller;

import com.lab.reservation.dto.BusinessDtos.BookingDto;
import com.lab.reservation.security.CurrentUser;
import com.lab.reservation.service.StatsService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/stats")
@RequiredArgsConstructor
public class StatsController {

    private final StatsService statsService;
    private final CurrentUser currentUser;

    @GetMapping("/overview")
    public Map<String, Object> overview() {
        return statsService.overview(currentUser.require());
    }

    @GetMapping("/booking-trend")
    public List<Map<String, Object>> trend(@RequestParam(defaultValue = "14") int days) {
        return statsService.bookingTrend(days, currentUser.require());
    }

    @GetMapping("/equipment-usage")
    public List<Map<String, Object>> usage(@RequestParam(defaultValue = "30") int days) {
        return statsService.equipmentUsage(days, currentUser.require());
    }

    @GetMapping("/status-distribution")
    public List<Map<String, Object>> status() {
        return statsService.statusDistribution(currentUser.require());
    }

    @GetMapping("/category-distribution")
    public List<Map<String, Object>> category() {
        currentUser.require();
        return statsService.categoryDistribution();
    }

    @GetMapping("/recent-bookings")
    public List<BookingDto> recent() {
        return statsService.recentBookings(currentUser.require());
    }
}
