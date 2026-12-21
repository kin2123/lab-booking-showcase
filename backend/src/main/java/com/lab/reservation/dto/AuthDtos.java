package com.lab.reservation.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record LoginRequest(
            @NotBlank(message = "请输入用户名")
            @Size(min = 3, max = 64, message = "用户名长度应为 3-64 个字符")
            String username,
            @NotBlank(message = "请输入密码")
            @Size(min = 6, max = 64, message = "密码长度应为 6-64 个字符")
            String password) {
    }

    public record RegisterRequest(
            @NotBlank(message = "请输入用户名")
            @Size(min = 3, max = 32, message = "用户名长度应为 3-32 个字符")
            @Pattern(regexp = "^[A-Za-z0-9_]+$", message = "用户名只能包含字母、数字和下划线")
            String username,
            @NotBlank(message = "请输入密码")
            @Size(min = 6, max = 64, message = "密码长度应为 6-64 个字符")
            String password,
            @NotBlank(message = "请输入真实姓名")
            @Size(min = 2, max = 32, message = "真实姓名长度应为 2-32 个字符")
            String realName,
            @Pattern(regexp = "^(student|teacher)$", message = "角色仅支持学生或教师")
            String role,
            @Size(max = 32, message = "学号不能超过 32 个字符")
            String studentNo,
            @Size(max = 32, message = "手机号不能超过 32 个字符")
            String phone) {
    }

    public record ProfileUpdateRequest(
            @Size(min = 2, max = 32, message = "真实姓名长度应为 2-32 个字符")
            String realName,
            @Size(max = 32, message = "手机号不能超过 32 个字符")
            String phone,
            @Size(max = 128, message = "邮箱不能超过 128 个字符")
            String email) {
    }

    public record PasswordChangeRequest(
            @NotBlank(message = "请输入原密码")
            String oldPassword,
            @NotBlank(message = "请输入新密码")
            @Size(min = 6, max = 64, message = "新密码长度应为 6-64 个字符")
            String newPassword) {
    }

    public record AdminPasswordResetRequest(
            @NotBlank(message = "请输入新密码")
            @Size(min = 6, max = 64, message = "新密码长度应为 6-64 个字符")
            String newPassword) {
    }

    public record UserCreateRequest(
            @NotBlank(message = "请输入用户名")
            @Size(min = 3, max = 32, message = "用户名长度应为 3-32 个字符")
            String username,
            @NotBlank(message = "请输入密码")
            @Size(min = 6, max = 64, message = "密码长度应为 6-64 个字符")
            String password,
            @NotBlank(message = "请输入真实姓名")
            @Size(min = 2, max = 32, message = "真实姓名长度应为 2-32 个字符")
            String realName,
            @Pattern(regexp = "^(student|teacher|admin)$", message = "角色不正确")
            String role,
            String studentNo,
            String phone) {
    }

    public record UserDto(
            Long id,
            String username,
            String realName,
            String role,
            String studentNo,
            String phone,
            String email,
            String avatar,
            String status,
            LocalDateTime createdAt) {
    }

    public record TokenDto(String accessToken, String tokenType, UserDto user) {
    }
}
