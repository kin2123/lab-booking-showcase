package com.lab.reservation.controller;

import com.lab.reservation.dto.BusinessDtos.LabDto;
import com.lab.reservation.dto.BusinessDtos.LabRequest;
import com.lab.reservation.security.CurrentUser;
import com.lab.reservation.service.LabService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/labs")
@RequiredArgsConstructor
public class LabController {

    private final LabService labService;
    private final CurrentUser currentUser;

    @GetMapping
    public List<LabDto> list() {
        currentUser.require();
        return labService.list();
    }

    @PostMapping
    public ResponseEntity<LabDto> create(@Valid @RequestBody LabRequest request) {
        currentUser.requireAdmin();
        return ResponseEntity.status(HttpStatus.CREATED).body(labService.create(request));
    }

    @PutMapping("/{id}")
    public LabDto update(@PathVariable Long id, @Valid @RequestBody LabRequest request) {
        currentUser.requireAdmin();
        return labService.update(id, request);
    }

    @DeleteMapping("/{id}")
    public Map<String, Object> delete(@PathVariable Long id) {
        currentUser.requireAdmin();
        labService.delete(id);
        return Map.of("message", "删除成功");
    }
}
