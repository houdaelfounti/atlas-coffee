package com.atlas.community.config;

import com.alibaba.csp.sentinel.slots.block.RuleConstant;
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
 * Hot-parameter flow rules ("热点规则"): the limit applies per value of the first argument, the customer's
 * id, so one customer posting in a loop is slowed down while everyone else posts normally. A plain QPS
 * rule would block all customers together. From {@link CommunityProperties}, reloaded on a Nacos change.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SentinelRules {

    public static final String POST = "communityPost";
    public static final String COMMENT = "communityComment";
    private static final int WINDOW_SECONDS = 60;

    private final CommunityProperties properties;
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
        String description = String.format("%s <= %d per customer per minute, %s <= %d per customer per minute",
                POST, properties.getPostsPerMinute(), COMMENT, properties.getCommentsPerMinute());
        if (description.equals(applied)) {
            return;
        }
        ParamFlowRuleManager.loadRules(List.of(
                perCustomer(POST, properties.getPostsPerMinute()),
                perCustomer(COMMENT, properties.getCommentsPerMinute())));
        log.info("Sentinel rules {}: {}", applied == null ? "loaded" : "reloaded from Nacos Config", description);
        applied = description;
    }

    private static ParamFlowRule perCustomer(String resource, int perMinute) {
        ParamFlowRule rule = new ParamFlowRule(resource);
        rule.setGrade(RuleConstant.FLOW_GRADE_QPS);
        rule.setParamIdx(0);
        rule.setCount(Math.max(perMinute, 1));
        rule.setDurationInSec(WINDOW_SECONDS);
        return rule;
    }
}
