package com.atlas.order.service.support;

import com.atlas.common.exception.BizException;
import com.atlas.common.result.ResultCode;
import com.atlas.order.config.StoreProperties;
import com.atlas.order.vo.StoreStatusVO;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.context.scope.refresh.RefreshScopeRefreshedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.time.LocalTime;
import java.time.ZoneId;

/**
 * Opening hours (BR-01). Always reads the current {@link StoreProperties}, which Spring Cloud rebinds
 * when service-order.yaml changes in Nacos Config, so new hours apply to the next order without a restart.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class StoreClock {

    private final StoreProperties properties;

    private String lastHours;

    @PostConstruct
    public void init() {
        lastHours = hours();
        log.info("Store hours: {} ({})", lastHours, properties.getZone());
    }

    /** Open from openHour (inclusive) to closeHour (exclusive), in the store's time zone. */
    public boolean isOpenNow() {
        int hour = LocalTime.now(ZoneId.of(properties.getZone())).getHour();
        return hour >= properties.getOpenHour() && hour < properties.getCloseHour();
    }

    public void requireOpen() {
        if (!isOpenNow()) {
            throw new BizException(ResultCode.STORE_CLOSED, "The store is closed. Opening hours: " + hours());
        }
    }

    public StoreStatusVO status() {
        return new StoreStatusVO(hours(), properties.getOpenHour(), properties.getCloseHour(),
                properties.getZone(), isOpenNow());
    }

    /** Demo evidence for the Nacos Config refresh: one log line when the hours actually change. */
    @EventListener(RefreshScopeRefreshedEvent.class)
    public synchronized void onConfigRefresh() {
        String hours = hours();
        if (!hours.equals(lastHours)) {
            log.info("Store hours changed from Nacos Config: {} -> {}", lastHours, hours);
            lastHours = hours;
        }
    }

    private String hours() {
        return String.format("%02d:00 to %02d:00", properties.getOpenHour(), properties.getCloseHour());
    }
}
