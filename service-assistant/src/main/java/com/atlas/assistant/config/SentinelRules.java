package com.atlas.assistant.config;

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
 * Two Sentinel rules, from {@link AssistantProperties} and reloaded on a Nacos Config change:
 * a flow rule on chat messages (the model costs money per call) and a circuit breaker on the model call,
 * so a failing model is skipped for a while and the rule-based assistant answers at once.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SentinelRules {

    public static final String CHAT = "assistantChat";
    public static final String LLM = "assistantLlm";

    private final AssistantProperties properties;
    private String applied;

    /** Not @PostConstruct: see service-order's SentinelRules (the dashboard address must be set first). */
    @EventListener(ApplicationReadyEvent.class)
    public void load() {
        apply();
    }

    @EventListener(RefreshScopeRefreshedEvent.class)
    public void onConfigRefresh() {
        apply();
    }

    private synchronized void apply() {
        AssistantProperties.Breaker b = properties.getBreaker();
        String description = String.format("%s <= %s QPS; circuit breaker on %s opens for %d s when more than %.0f%%"
                        + " of >= %d calls fail within %d s",
                CHAT, properties.getChatQps(), LLM, b.getOpenSeconds(), b.getErrorRatio() * 100, b.getMinRequests(),
                b.getStatWindowSeconds());
        if (description.equals(applied)) {
            return;
        }
        FlowRule flow = new FlowRule(CHAT);
        flow.setGrade(RuleConstant.FLOW_GRADE_QPS);
        flow.setCount(properties.getChatQps());
        FlowRuleManager.loadRules(List.of(flow));

        DegradeRule breaker = new DegradeRule(LLM);
        breaker.setGrade(CircuitBreakerStrategy.ERROR_RATIO.getType());
        breaker.setCount(b.getErrorRatio());
        breaker.setMinRequestAmount(b.getMinRequests());
        breaker.setStatIntervalMs(b.getStatWindowSeconds() * 1000);
        breaker.setTimeWindow(b.getOpenSeconds());
        DegradeRuleManager.loadRules(List.of(breaker));

        log.info("Sentinel rules {}: {}", applied == null ? "loaded" : "reloaded from Nacos Config", description);
        applied = description;
    }
}
