package com.atlas.order.service.support;

import com.atlas.common.dto.BeansEarnedDTO;
import com.atlas.order.client.Remote;
import com.atlas.order.client.RewardsClient;
import com.atlas.order.entity.Order;
import com.atlas.order.mapper.OrderMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

import static com.atlas.common.enums.OrderStatus.PICKED_UP;

/**
 * Credits Atlas Rewards beans for picked-up orders (BR-13, BR-16). The customer is at the counter, so a
 * pickup never waits for or fails because of rewards: the credit is attempted once right away and, if
 * service-user cannot be reached, again by RewardsRetryJob until it is confirmed. service-user credits
 * each order number once, so a retry after a lost answer never doubles the beans.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RewardsCreditor {

    /** Orders picked up longer ago than this are no longer retried (the log shows they were missed). */
    private static final int RETRY_DAYS = 7;
    private static final int RETRY_BATCH = 50;

    private final RewardsClient rewardsClient;
    private final OrderMapper orderMapper;

    /** Returns whether service-user confirmed the credit; never throws. */
    public boolean credit(Order order) {
        BeansEarnedDTO earned;
        try {
            earned = Remote.call("service-user",
                    () -> rewardsClient.earn(order.getUserId(), order.getOrderNo(), order.getPayAmount(),
                            order.getBeanBoost() == null ? BeanBoost.NONE : order.getBeanBoost()));
        } catch (RuntimeException e) {
            log.warn("Order {}: beans not credited yet ({}); the retry job will try again", order.getOrderNo(),
                    e.getMessage());
            return false;
        }
        int beans = earned != null && earned.isMember() ? earned.getBeans() : 0;
        orderMapper.update(null, new LambdaUpdateWrapper<Order>()
                .eq(Order::getOrderNo, order.getOrderNo())
                .isNull(Order::getBeansEarned)
                .set(Order::getBeansEarned, beans));
        if (earned != null && earned.isMember()) {
            log.info("Order {}: {} beans credited to user {} ({})", order.getOrderNo(), beans, order.getUserId(),
                    earned.getLevel());
        } else {
            log.info("Order {}: user {} is not an Atlas Rewards member, no beans", order.getOrderNo(),
                    order.getUserId());
        }
        return true;
    }

    /** Picked-up orders whose credit was never confirmed. Returns how many are now confirmed. */
    public int retryPending() {
        List<Order> pending = orderMapper.selectList(new LambdaQueryWrapper<Order>()
                .eq(Order::getStatus, PICKED_UP.name())
                .isNull(Order::getBeansEarned)
                .ge(Order::getPickupTime, LocalDateTime.now().minusDays(RETRY_DAYS))
                .orderByAsc(Order::getPickupTime)
                .last("LIMIT " + RETRY_BATCH));
        int done = 0;
        for (Order order : pending) {
            if (credit(order)) {
                done++;
            }
        }
        return done;
    }
}
