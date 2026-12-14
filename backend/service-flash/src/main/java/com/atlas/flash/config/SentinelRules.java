package com.atlas.flash.config;

import com.alibaba.csp.sentinel.slots.block.RuleConstant;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRule;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRuleManager;
import com.alibaba.csp.sentinel.slots.block.flow.param.ParamFlowRule;
import com.alibaba.csp.sentinel.slots.block.flow.param.ParamFlowRuleManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.cloud.context.scope.refresh.RefreshScopeRefreshedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Two rules on the same resource, "flashGrab":
 * <ul>
 *   <li>a flow rule (QPS) for the whole crowd, so a spike is answered "tap again" in microseconds instead of
 *       queueing until every thread is busy;</li>
 *   <li>a hot-parameter rule per customer id, so one customer (or a script) tapping in a loop is slowed down
 *       without taking turns from anyone else.</li>
 * </ul>
 * From {@link FlashProperties}, reloaded when Nacos Config changes.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SentinelRules {

    public static final String GRAB = "flashGrab";

    private final FlashProperties properties;
    private String applied;

    /** Not @PostConstruct: Sentinel must not be initialised before the dashboard address is set. */
    @EventListener(ApplicationReadyEvent.class)
    public void load() {
        apply();
    }

    @EventListener(RefreshScopeRefreshedEvent.class)
    public void onConfigRefresh() {
        apply();
    }

    private synchronized void apply() {
        int qps = Math.max(properties.getGrabQps(), 1);
        int taps = Math.max(properties.getTapsPerSecond(), 1);
        String description = String.format("%s <= %d per second for everyone, <= %d per second per customer", GRAB, qps, taps);
        if (description.equals(applied)) {
            return;
        }
        FlowRule crowd = new FlowRule(GRAB);
        crowd.setGrade(RuleConstant.FLOW_GRADE_QPS);
        crowd.setCount(qps);
        FlowRuleManager.loadRules(List.of(crowd));

        ParamFlowRule perCustomer = new ParamFlowRule(GRAB);
        perCustomer.setGrade(RuleConstant.FLOW_GRADE_QPS);
        perCustomer.setParamIdx(0);
        perCustomer.setCount(taps);
        perCustomer.setDurationInSec(1);
        ParamFlowRuleManager.loadRules(List.of(perCustomer));

        log.info("Sentinel rules {}: {}", applied == null ? "loaded" : "reloaded from Nacos Config", description);
        applied = description;
    }
}
