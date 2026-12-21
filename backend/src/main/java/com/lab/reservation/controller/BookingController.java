package com.lab.reservation.controller;

import com.lab.reservation.common.PageResponse;
import com.lab.reservation.dto.BusinessDtos.ApproveRequest;
import com.lab.reservation.dto.BusinessDtos.BookingCreateRequest;
import com.lab.reservation.dto.BusinessDtos.BookingDto;
import com.lab.reservation.dto.BusinessDtos.RejectRequest;
import com.lab.reservation.security.CurrentUser;
import com.lab.reservation.service.BookingService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/bookings")
@RequiredArgsConstructor
public class BookingController {

    private final BookingService bookingService;
    private final CurrentUser currentUser;

    @PostMapping
    public ResponseEntity<BookingDto> create(@Valid @RequestBody BookingCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(bookingService.create(currentUser.require(), request));
    }

    @GetMapping("/my")
    public PageResponse<BookingDto> my(
            @RequestParam(required = false, name = "status") String status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(name = "page_size", defaultValue = "10") int pageSize) {
        return bookingService.myBookings(currentUser.require(), status, page, pageSize);
    }

    @GetMapping("/pending-count")
    public Map<String, Object> pendingCount() {
        currentUser.requireAdmin();
        return Map.of("count", bookingService.pendingCount());
    }

    @GetMapping("/upcoming")
    public List<BookingDto> upcoming() {
        return bookingService.upcoming(currentUser.require());
    }

    @GetMapping("/calendar")
    public List<BookingDto> calendar(@RequestParam String month) {
        return bookingService.calendar(currentUser.require(), month);
    }

    @GetMapping
    public PageResponse<BookingDto> all(
            @RequestParam(required = false, name = "status") String status,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false, name = "date")
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(name = "page_size", defaultValue = "10") int pageSize) {
        currentUser.requireAdmin();
        return bookingService.all(status, keyword, date, page, pageSize);
    }

    @PostMapping("/{id}/approve")
    public BookingDto approve(@PathVariable Long id, @Valid @RequestBody(required = false) ApproveRequest request) {
        return bookingService.approve(id, request == null ? new ApproveRequest(null) : request,
                currentUser.requireAdmin());
    }

    @PostMapping("/{id}/reject")
    public BookingDto reject(@PathVariable Long id, @Valid @RequestBody RejectRequest request) {
        return bookingService.reject(id, request, currentUser.requireAdmin());
    }

    @PostMapping("/{id}/cancel")
    public BookingDto cancel(@PathVariable Long id) {
        return bookingService.cancel(id, currentUser.require());
    }

    @PostMapping("/{id}/checkin")
    public BookingDto checkin(@PathVariable Long id) {
        return bookingService.checkin(id, currentUser.require());
    }

    @PostMapping("/{id}/checkout")
    public BookingDto checkout(@PathVariable Long id) {
        return bookingService.checkout(id, currentUser.require());
    }
}
