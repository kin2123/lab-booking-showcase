package com.lab.reservation.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 预约状态定时推进器。
 *
 * <p>项目里 expirePastBookings / completeOverdueBookings 原本只挂在查询接口上，
 * 也就是说「没人打开页面，状态就不推进」——过期的 pending/approved 一直占着时段，
 * 超时未签退的 checked_in 永远停在 checked_in，统计报表随之失真。
 * 这里用固定间隔在后台补一次，查询接口里的同步调用保留作为即时性兜底。</p>
 *
 * <p>可用 {@code app.status-sync.enabled=false} 关闭（集成测试中关闭，避免定时任务
 * 与每个用例前的数据库重置互相干扰）。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.status-sync.enabled", havingValue = "true", matchIfMissing = true)
public class BookingStatusScheduler {

    private final BookingService bookingService;

    @Scheduled(
            initialDelayString = "${app.status-sync.initial-delay-ms:30000}",
            fixedDelayString = "${app.status-sync.fixed-delay-ms:60000}")
    public void syncStatuses() {
        try {
            bookingService.syncStatuses();
        } catch (Exception ex) {
            // 定时任务抛异常会被调度器吞掉且下次照常执行，这里主动记录，便于排查。
            log.warn("预约状态定时同步失败：{}", ex.toString());
        }
    }
}
