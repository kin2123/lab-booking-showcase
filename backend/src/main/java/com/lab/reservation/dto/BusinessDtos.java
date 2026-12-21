package com.lab.reservation.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

public final class BusinessDtos {

    private BusinessDtos() {
    }

    public record LabDto(
            Long id, String name, String code, String building, String room,
            Integer capacity, LocalTime openTime, LocalTime closeTime,
            String description, String status, long equipmentCount) {
    }

    public record LabRequest(
            @NotBlank(message = "请输入实验室名称") String name,
            @NotBlank(message = "请输入实验室编号") String code,
            @NotBlank(message = "请输入楼栋") String building,
            @NotBlank(message = "请输入房间号") String room,
            @NotNull(message = "请输入容量") @Min(1) @Max(500) Integer capacity,
            @NotNull(message = "请选择开放时间") LocalTime openTime,
            @NotNull(message = "请选择关闭时间") LocalTime closeTime,
            String description,
            String status) {
    }

    public record CategoryDto(Long id, String name, String description, Integer sortOrder, long equipmentCount) {
    }

    public record CategoryRequest(
            @NotBlank(message = "请输入分类名称") String name,
            String description,
            Integer sortOrder) {
    }

    public record EquipmentDto(
            Long id, String code, String name,
            Long categoryId, String categoryName,
            Long labId, String labName, String labRoom,
            String brand, String model, String description, String specs, String imageUrl,
            String status, Integer maxHours, Integer advanceDays, Boolean requiresApproval,
            String custodian, LocalDate purchaseDate, long bookingCount) {
    }

    public record EquipmentRequest(
            @NotBlank(message = "请输入设备编号") String code,
            @NotBlank(message = "请输入设备名称") String name,
            @NotNull(message = "请选择设备分类") Long categoryId,
            @NotNull(message = "请选择所属实验室") Long labId,
            String brand,
            String model,
            String description,
            String specs,
            String imageUrl,
            // 允许缺省（编辑时表示保持原状态），但一旦提供就必须是受支持的状态值，
            // 否则会写进 "AVAILABLE" 之类的脏值，让所有 equals 判断失效、设备永久不可用。
            @Pattern(regexp = "^(available|maintenance|disabled)$",
                    message = "设备状态只能是 available、maintenance 或 disabled") String status,
            @NotNull(message = "请输入单次最长预约时长") @Min(1) @Max(24) Integer maxHours,
            @NotNull(message = "请输入可提前预约天数") @Min(1) @Max(60) Integer advanceDays,
            Boolean requiresApproval,
            String custodian,
            LocalDate purchaseDate) {
    }

    public record SlotDto(LocalDateTime start, LocalDateTime end, boolean available, String reason) {
    }

    public record AvailabilityDto(
            Long equipmentId, LocalDate date, LocalTime openTime, LocalTime closeTime, List<SlotDto> slots) {
    }

    public record BookingCreateRequest(
            @NotNull(message = "请选择设备") Long equipmentId,
            @NotNull(message = "请选择开始时间") LocalDateTime startTime,
            @NotNull(message = "请选择结束时间") LocalDateTime endTime,
            @NotBlank(message = "请填写使用用途")
            @Size(min = 2, max = 255, message = "使用用途长度应为 2-255 个字符")
            String purpose,
            @NotNull(message = "请填写使用人数") @Min(1) @Max(100) Integer attendees) {
    }

    public record ApproveRequest(@Size(max = 255, message = "审批意见不能超过 255 个字符") String remark) {
    }

    public record RejectRequest(
            @NotBlank(message = "请填写驳回原因")
            @Size(min = 2, max = 255, message = "驳回原因长度应为 2-255 个字符")
            String reason) {
    }

    public record BookingDto(
            Long id, String bookingNo,
            Long userId, String userName, String userRole,
            Long equipmentId, String equipmentName, String equipmentCode,
            Long labId, String labName,
            LocalDateTime startTime, LocalDateTime endTime,
            String purpose, Integer attendees, String status,
            String approverName, LocalDateTime approvedAt, String approveRemark,
            String rejectReason, LocalDateTime checkinAt, LocalDateTime checkoutAt,
            LocalDateTime createdAt) {
    }

    public record WaitlistDto(
            Long id, Long userId, String userName,
            Long equipmentId, String equipmentName, String equipmentCode,
            Long labId, String labName,
            LocalDateTime startTime, LocalDateTime endTime,
            String purpose, Integer attendees, String status,
            Long promotedBookingId, String promotedBookingNo,
            LocalDateTime notifiedAt, LocalDateTime createdAt) {
    }

    public record NotificationDto(
            Long id, String title, String content, String notifyType,
            Long relatedId, Boolean isRead, LocalDateTime createdAt) {
    }

    public record MaintenanceRequest(
            String recordType,
            @NotBlank(message = "请输入维护标题") String title,
            String description,
            @NotNull(message = "请选择开始时间") LocalDateTime startTime,
            LocalDateTime endTime,
            String cost,
            String operator,
            Boolean setMaintenance) {
    }

    public record MaintenanceDto(
            Long id, String recordType, String title, String description,
            LocalDateTime startTime, LocalDateTime endTime,
            String cost, String operator, String status) {
    }
}
