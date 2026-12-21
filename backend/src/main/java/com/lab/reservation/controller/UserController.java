package com.lab.reservation.controller;

import com.lab.reservation.common.PageResponse;
import com.lab.reservation.dto.AuthDtos.AdminPasswordResetRequest;
import com.lab.reservation.dto.AuthDtos.UserCreateRequest;
import com.lab.reservation.dto.AuthDtos.UserDto;
import com.lab.reservation.security.CurrentUser;
import com.lab.reservation.service.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;
    private final CurrentUser currentUser;

    @GetMapping
    public PageResponse<UserDto> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String role,
            @RequestParam(required = false, name = "status") String status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(name = "page_size", defaultValue = "10") int pageSize) {
        currentUser.requireAdmin();
        return userService.list(keyword, role, status, page, pageSize);
    }

    @PostMapping
    public ResponseEntity<UserDto> create(@Valid @RequestBody UserCreateRequest request) {
        currentUser.requireAdmin();
        return ResponseEntity.status(HttpStatus.CREATED).body(userService.create(request));
    }

    @PatchMapping("/{userId}/status")
    public Map<String, Object> updateStatus(@PathVariable Long userId, @RequestParam String status) {
        userService.updateStatus(userId, status, currentUser.requireAdmin());
        return Map.of("message", "状态已更新");
    }

    @PostMapping("/{userId}/reset-password")
    public Map<String, Object> resetPassword(@PathVariable Long userId,
                                             @Valid @RequestBody AdminPasswordResetRequest request) {
        userService.resetPassword(userId, request.newPassword(), currentUser.requireAdmin());
        return Map.of("message", "密码已重置，该用户需要重新登录");
    }

    @PatchMapping("/{userId}/role")
    public Map<String, Object> updateRole(@PathVariable Long userId, @RequestParam String role) {
        userService.updateRole(userId, role, currentUser.requireAdmin());
        return Map.of("message", "角色已更新");
    }
}
