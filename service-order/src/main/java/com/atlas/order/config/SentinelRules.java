package com.atlas.order.config;

import com.alibaba.csp.sentinel.slots.block.RuleConstant;
import com.alibaba.csp.sentinel.slots.block.degrade.DegradeRule;
import com.alibaba.csp.sentinel.slots.block.degrade.DegradeRuleManager;
import com.alibaba.csp.sentinel.slots.block.degrade.circuitbreaker.CircuitBreakerStrategy;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRule;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRuleManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.cloud.context.scope.refresh.RefreshScopeRefreshedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Loads the Sentinel rules from {@link SentinelRuleProperties} at startup, and again whenever a Nacos
 * Config change touches them. Rules edited in the Sentinel Dashboard live only in memory: a restart or
 * a later Nacos change replaces them with the configured ones.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SentinelRules {

    /** Resource name of the order placement flow rule (see OrderServiceImpl.place). */
    public static final String PLACE_ORDER = "placeOrder";

    private final SentinelRuleProperties properties;

    /** What was last loaded, so an unrelated config change does not reload the rules. */
    private String applied;

    /**
     * Not @PostConstruct: touching FlowRuleManager initialises Sentinel's static config, and it must not
     * happen before Spring Cloud Alibaba has copied spring.cloud.sentinel.transport.* (dashboard address,
     * client ip, port) into it, or the service never shows up in the dashboard.
     */
    @EventListener(ApplicationReadyEvent.class)
    public void load() {
        apply();
    }

    /** Published after a Nacos Config change has been bound to the @ConfigurationProperties beans. */
    @EventListener(RefreshScopeRefreshedEvent.class)
    public void onConfigRefresh() {
        apply();
    }

    private synchronized void apply() {
        String description = describe();
        if (description.equals(applied)) {
            return;
        }
        FlowRuleManager.loadRules(List.of(placeOrderRule()));
        DegradeRuleManager.loadRules(breakerRules());
        log.info("Sentinel rules {}: {}", applied == null ? "loaded" : "reloaded from Nacos Config", description);
        applied = description;
    }

    private FlowRule placeOrderRule() {
        FlowRule rule = new FlowRule(PLACE_ORDER);
        rule.setGrade(RuleConstant.FLOW_GRADE_QPS);
        rule.setCount(properties.getPlaceOrderQps());
        return rule;
    }

    private List<DegradeRule> breakerRules() {
        SentinelRuleProperties.Breaker breaker = properties.getBreaker();
        return breaker.getResources().stream().map(resource -> {
            DegradeRule rule = new DegradeRule(resource);
            rule.setGrade(CircuitBreakerStrategy.ERROR_RATIO.getType());
            rule.setCount(breaker.getErrorRatio());
            rule.setMinRequestAmount(breaker.getMinRequests());
            rule.setStatIntervalMs(breaker.getStatWindowSeconds() * 1000);
            rule.setTimeWindow(breaker.getOpenSeconds());
            return rule;
        }).toList();
    }

    private String describe() {
        SentinelRuleProperties.Breaker b = properties.getBreaker();
        return String.format("%s <= %s QPS; circuit breaker on %s opens for %d s when more than %.0f%% of >= %d calls"
                        + " fail within %d s",
                PLACE_ORDER, properties.getPlaceOrderQps(), b.getResources(), b.getOpenSeconds(),
                b.getErrorRatio() * 100, b.getMinRequests(), b.getStatWindowSeconds());
    }
}
