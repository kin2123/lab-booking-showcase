package com.lab.reservation.controller;

import com.lab.reservation.dto.BusinessDtos.NotificationDto;
import com.lab.reservation.security.CurrentUser;
import com.lab.reservation.service.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationService notificationService;
    private final CurrentUser currentUser;

    @GetMapping
    public List<NotificationDto> list(
            @RequestParam(name = "unread_only", defaultValue = "false") boolean unreadOnly,
            @RequestParam(defaultValue = "20") int limit) {
        return notificationService.list(currentUser.require(), unreadOnly, limit);
    }

    @GetMapping("/unread-count")
    public Map<String, Object> unreadCount() {
        return Map.of("count", notificationService.unreadCount(currentUser.require()));
    }

    @PostMapping("/{id}/read")
    public Map<String, Object> markRead(@PathVariable Long id) {
        notificationService.markRead(id, currentUser.require());
        return Map.of("message", "已读");
    }

    @PostMapping("/read-all")
    public Map<String, Object> markAllRead() {
        notificationService.markAllRead(currentUser.require());
        return Map.of("message", "全部已读");
    }
}
