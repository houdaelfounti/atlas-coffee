package com.atlas.order.job;

import com.atlas.order.service.support.RewardsCreditor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * BR-16 and BR-23: beans and gift coupons for a pickup that happened while service-user was unreachable are
 * credited later.
 * Safe on several instances: service-user credits an order number, and a gift ref, once.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RewardsRetryJob {

    private final RewardsCreditor rewardsCreditor;

    @Scheduled(fixedDelayString = "${atlas.order.rewards-retry-interval-ms:60000}",
               initialDelayString = "${atlas.order.rewards-retry-interval-ms:60000}")
    public void creditMissedPickups() {
        int credited = rewardsCreditor.retryPending();
        if (credited > 0) {
            log.info("Rewards retry job: credited {} picked-up order(s)", credited);
        }
    }
}
