package com.lab.reservation.controller;

import com.lab.reservation.common.PageResponse;
import com.lab.reservation.dto.BusinessDtos.AvailabilityDto;
import com.lab.reservation.dto.BusinessDtos.EquipmentDto;
import com.lab.reservation.dto.BusinessDtos.EquipmentRequest;
import com.lab.reservation.dto.BusinessDtos.MaintenanceDto;
import com.lab.reservation.dto.BusinessDtos.MaintenanceRequest;
import com.lab.reservation.security.CurrentUser;
import com.lab.reservation.service.EquipmentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/equipment")
@RequiredArgsConstructor
public class EquipmentController {

    private final EquipmentService equipmentService;
    private final CurrentUser currentUser;

    @GetMapping
    public PageResponse<EquipmentDto> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false, name = "category_id") Long categoryId,
            @RequestParam(required = false, name = "lab_id") Long labId,
            @RequestParam(required = false, name = "status") String status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(name = "page_size", defaultValue = "12") int pageSize) {
        currentUser.require();
        return equipmentService.list(keyword, categoryId, labId, status, page, pageSize);
    }

    @GetMapping("/{id}")
    public EquipmentDto get(@PathVariable Long id) {
        currentUser.require();
        return equipmentService.get(id);
    }

    @PostMapping
    public ResponseEntity<EquipmentDto> create(@Valid @RequestBody EquipmentRequest request) {
        currentUser.requireAdmin();
        return ResponseEntity.status(HttpStatus.CREATED).body(equipmentService.create(request));
    }

    @PutMapping("/{id}")
    public EquipmentDto update(@PathVariable Long id, @Valid @RequestBody EquipmentRequest request) {
        currentUser.requireAdmin();
        return equipmentService.update(id, request);
    }

    @PatchMapping("/{id}/status")
    public Map<String, Object> updateStatus(@PathVariable Long id, @RequestParam String status) {
        currentUser.requireAdmin();
        int[] result = equipmentService.updateStatus(id, status);
        return Map.of("message", "设备状态已更新",
                "cancelled_bookings", result[0],
                "expired_waitlists", result[1]);
    }

    @DeleteMapping("/{id}")
    public Map<String, Object> delete(@PathVariable Long id) {
        currentUser.requireAdmin();
        equipmentService.delete(id);
        return Map.of("message", "删除成功");
    }

    @GetMapping("/{id}/availability")
    public AvailabilityDto availability(
            @PathVariable Long id,
            @RequestParam(name = "date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        currentUser.require();
        return equipmentService.availability(id, date);
    }

    @GetMapping("/{id}/maintenance")
    public List<MaintenanceDto> maintenance(@PathVariable Long id) {
        currentUser.require();
        return equipmentService.maintenance(id);
    }

    @PostMapping("/{id}/maintenance")
    public ResponseEntity<Map<String, Object>> addMaintenance(
            @PathVariable Long id, @Valid @RequestBody MaintenanceRequest request) {
        currentUser.requireAdmin();
        int[] result = equipmentService.addMaintenance(id, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of(
                "message", "维护记录已添加",
                "cancelled_bookings", result[0],
                "expired_waitlists", result[1]));
    }
}
