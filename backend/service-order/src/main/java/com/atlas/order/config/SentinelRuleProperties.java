package com.atlas.order.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

/**
 * Sentinel rules for service-order, bound from atlas.sentinel.*. They can be overridden in Nacos Config
 * (service-order.yaml) and are reloaded without a restart, see {@link SentinelRules}.
 */
@Data
@ConfigurationProperties(prefix = "atlas.sentinel")
public class SentinelRuleProperties {

    /** Flow rule: at most this many order placements per second; the rest get "the store is busy". */
    private double placeOrderQps = 5;

    private Breaker breaker = new Breaker();

    /**
     * Circuit breaker on remote calls. When more than {@code errorRatio} of at least {@code minRequests}
     * calls fail within {@code statWindowSeconds}, the call is not made for {@code openSeconds}: the Feign
     * fallback answers at once instead. Then one trial call decides whether to close again.
     */
    @Data
    public static class Breaker {

        /**
         * Sentinel resource names of the guarded Feign calls ("METHOD:http://service/path").
         * Only checks that run before any side effect are guarded: compensation calls (stock and
         * coupon restore) must always be attempted, so they never get a breaker.
         */
        private List<String> resources = new ArrayList<>(List.of(
                "POST:http://service-menu/menu/prices",
                "GET:http://service-user/user/{id}"));

        private double errorRatio = 0.5;

        private int minRequests = 3;

        private int statWindowSeconds = 10;

        private int openSeconds = 10;
    }
}
