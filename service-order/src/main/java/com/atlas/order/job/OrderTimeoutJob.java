package com.atlas.order.job;

import com.atlas.order.service.OrderLifecycleService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * BR-09: unpaid orders are cancelled after atlas.order.timeout-minutes, and their stock and coupon
 * come back. Safe to run on several instances at once: the conditional status update lets only one
 * of them restore anything (BR-12).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OrderTimeoutJob {

    private final OrderLifecycleService lifecycleService;

    @Scheduled(fixedDelayString = "${atlas.order.timeout-scan-interval-ms:30000}",
               initialDelayString = "${atlas.order.timeout-scan-interval-ms:30000}")
    public void cancelUnpaidOrders() {
        int cancelled = lifecycleService.cancelExpired();
        if (cancelled > 0) {
            log.info("Timeout job: cancelled {} unpaid order(s)", cancelled);
        }
    }
}
