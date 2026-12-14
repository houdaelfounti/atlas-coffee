package com.atlas.flash.service;

import com.atlas.flash.config.FlashProperties;
import com.atlas.flash.store.FlashStore;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.Map;

/**
 * Every few seconds: cups that were won but not ordered in time go back to the pool (BR-32), and the taps
 * Sentinel turned away are reported in one line instead of one line per tap. Safe on several instances:
 * the release script gives a cup back only once.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class FlashJanitor {

    private final FlashStore store;
    private final FlashService service;
    private final FlashProperties properties;
    private final Clock clock;

    @Scheduled(fixedDelayString = "${atlas.flash.janitor-interval-ms:5000}")
    public void run() {
        try {
            Map<String, Integer> released = store.releaseExpired(clock.millis());
            released.forEach((instance, cups) -> log.info("Flash {}: {} unclaimed cup(s) back in the pool (not ordered within {} s)",
                    instance, cups, properties.getClaimSeconds()));
        } catch (DataAccessException e) {
            log.debug("Flash janitor skipped, Redis cannot be reached: {}", e.getMessage());
        }
        long[] blocked = service.takeBlockedCounts();
        if (blocked[0] + blocked[1] > 0) {
            log.info("flashGrab: Sentinel turned away {} tap(s) by the crowd rule and {} by the per-customer rule",
                    blocked[0], blocked[1]);
        }
    }
}
