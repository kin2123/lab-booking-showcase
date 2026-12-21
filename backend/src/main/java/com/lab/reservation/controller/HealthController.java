package com.lab.reservation.controller;

import com.lab.reservation.config.AppProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequiredArgsConstructor
public class HealthController {

    private final AppProperties properties;

    @GetMapping("/api/health")
    public Map<String, Object> health() {
        return Map.of(
                "status", "ok",
                "app", "实验室设备预约与知识问答系统",
                "model", properties.getLlm().getModel());
    }

    @GetMapping("/")
    public Map<String, Object> root() {
        return Map.of("message", "实验室设备预约与知识问答系统", "docs", "/api/health");
    }
}
