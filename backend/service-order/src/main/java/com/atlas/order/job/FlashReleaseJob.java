package com.atlas.order.job;

import com.atlas.order.service.support.FlashReleaser;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** BR-34: cups of closed flash orders that service-flash did not take back at the time are returned later. */
@Slf4j
@Component
@RequiredArgsConstructor
public class FlashReleaseJob {

    private final FlashReleaser flashReleaser;

    @Scheduled(fixedDelayString = "${atlas.order.flash-release-retry-interval-ms:30000}",
               initialDelayString = "${atlas.order.flash-release-retry-interval-ms:30000}")
    public void returnPendingCups() {
        int done = flashReleaser.retryPending();
        if (done > 0) {
            log.info("Flash release job: returned the cups of {} closed order(s)", done);
        }
    }
}
