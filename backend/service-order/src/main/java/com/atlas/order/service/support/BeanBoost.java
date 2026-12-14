package com.atlas.order.service.support;

import com.atlas.order.client.PromoClient;
import com.atlas.order.client.Remote;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * The event bonus for an order paid now (BR-19), asked from service-promo and recorded on the order at
 * payment, like prices are recorded when the order is placed: the beans then follow the day the customer
 * paid, even if the order is picked up or credited (by the retry job) after the event.
 * <p>
 * A payment never waits for or fails because of a promotion: if service-promo cannot be reached, the order
 * simply earns the usual beans (fallback 100) and the log says so.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BeanBoost {

    static final int NONE = 100;
    private static final int MAX = 500;

    private final PromoClient promoClient;

    public int forPaymentNow(String orderNo) {
        try {
            Integer boost = Remote.call("service-promo", promoClient::boost);
            return boost == null ? NONE : Math.max(NONE, Math.min(boost, MAX));
        } catch (RuntimeException e) {
            log.warn("Order {}: no event bean boost, service-promo unavailable ({})", orderNo, e.getMessage());
            return NONE;
        }
    }
}
