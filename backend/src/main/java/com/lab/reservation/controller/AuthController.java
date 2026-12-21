package com.lab.reservation.controller;

import com.lab.reservation.dto.AuthDtos.LoginRequest;
import com.lab.reservation.dto.AuthDtos.PasswordChangeRequest;
import com.lab.reservation.dto.AuthDtos.ProfileUpdateRequest;
import com.lab.reservation.dto.AuthDtos.RegisterRequest;
import com.lab.reservation.dto.AuthDtos.TokenDto;
import com.lab.reservation.dto.AuthDtos.UserDto;
import com.lab.reservation.entity.User;
import com.lab.reservation.security.CurrentUser;
import com.lab.reservation.service.AuthService;
import com.lab.reservation.service.RateLimitService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final CurrentUser currentUser;
    private final RateLimitService rateLimitService;

    @PostMapping("/register")
    public ResponseEntity<TokenDto> register(@Valid @RequestBody RegisterRequest request,
                                             HttpServletRequest httpRequest) {
        rateLimitService.check("register:" + request.username(), 5, 3600);
        // 只按用户名限流的话，换个用户名就重置额度，等于没有限制。
        rateLimitService.check("register-ip:" + clientIp(httpRequest), 20, 3600);
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.register(request));
    }

    @PostMapping("/login")
    public TokenDto login(@Valid @RequestBody LoginRequest request, HttpServletRequest httpRequest) {
        rateLimitService.check("login:" + request.username(), 20, 60);
        // 同时按来源 IP 限流：既能挡住换用户名的大范围撞库，也避免把一个账号锁死成拒绝服务。
        rateLimitService.check("login-ip:" + clientIp(httpRequest), 60, 60);
        return authService.login(request);
    }

    /** 注销：令牌立即失效（tokenVersion 自增），不只是前端删掉 localStorage。 */
    @PostMapping("/logout")
    public Map<String, Object> logout() {
        authService.logout(currentUser.require());
        return Map.of("message", "已退出登录");
    }

    /**
     * 解析来源 IP。只取 X-Forwarded-For 的最后一跳：该值由本项目 Nginx 追加，
     * 前面的片段是客户端自行传入的，可伪造，不能作为限流依据。
     */
    private static String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (StringUtils.hasText(forwarded)) {
            String[] hops = forwarded.split(",");
            String last = hops[hops.length - 1].trim();
            if (!last.isEmpty()) {
                return last;
            }
        }
        return request.getRemoteAddr();
    }

    @GetMapping("/me")
    public UserDto me() {
        return authService.me(currentUser.require());
    }

    @PutMapping("/me")
    public UserDto updateProfile(@Valid @RequestBody ProfileUpdateRequest request) {
        return authService.updateProfile(currentUser.require(), request);
    }

    @PostMapping("/change-password")
    public Map<String, Object> changePassword(@Valid @RequestBody PasswordChangeRequest request) {
        return authService.changePassword(currentUser.require(), request);
    }
}
