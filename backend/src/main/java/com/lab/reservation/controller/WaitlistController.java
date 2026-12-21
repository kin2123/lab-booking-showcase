package com.lab.reservation.controller;

import com.lab.reservation.dto.BusinessDtos.BookingCreateRequest;
import com.lab.reservation.dto.BusinessDtos.WaitlistDto;
import com.lab.reservation.security.CurrentUser;
import com.lab.reservation.service.WaitlistService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/waitlist")
@RequiredArgsConstructor
public class WaitlistController {

    private final WaitlistService waitlistService;
    private final CurrentUser currentUser;

    @PostMapping
    public ResponseEntity<WaitlistDto> create(@Valid @RequestBody BookingCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(waitlistService.create(currentUser.require(), request));
    }

    @GetMapping("/my")
    public List<WaitlistDto> my() {
        return waitlistService.my(currentUser.require());
    }

    @DeleteMapping("/{id}")
    public Map<String, Object> cancel(@PathVariable Long id) {
        waitlistService.cancel(id, currentUser.require());
        return Map.of("message", "候补已取消");
    }
}
