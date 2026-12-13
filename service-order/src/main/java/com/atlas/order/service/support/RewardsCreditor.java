package com.atlas.order.service.support;

import com.atlas.common.dto.BeansEarnedDTO;
import com.atlas.common.dto.GrantDTO;
import com.atlas.common.dto.GrantRequest;
import com.atlas.common.dto.OfferGiftDTO;
import com.atlas.common.exception.BizException;
import com.atlas.common.result.ResultCode;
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
 * Credits what a picked-up order earns in Atlas Rewards: its beans (BR-13, BR-16) and, if an offer promised
 * one, a gift coupon for the next visit (BR-23). The customer is at the counter, so a pickup never waits for or
 * fails because of rewards: each credit is attempted once right away and, if service-user cannot be reached,
 * again by RewardsRetryJob until it is confirmed. service-user credits each order number (beans) and each
 * gift ref once, so a retry after a lost answer never doubles anything.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RewardsCreditor {

    static final String GIFT_PENDING = "PENDING";
    static final String GIFT_GIVEN = "GIVEN";
    static final String GIFT_SKIPPED = "SKIPPED";

    /** Orders picked up longer ago than this are no longer retried (the log shows they were missed). */
    private static final int RETRY_DAYS = 7;
    private static final int RETRY_BATCH = 50;

    private final RewardsClient rewardsClient;
    private final OrderMapper orderMapper;
    private final OrderAssembler assembler;

    /** Returns whether service-user confirmed everything this order earns; never throws. */
    public boolean credit(Order order) {
        boolean beans = order.getBeansEarned() != null || creditBeans(order);
        boolean gift = !GIFT_PENDING.equals(order.getGiftState()) || giveGift(order);
        return beans && gift;
    }

    /** Picked-up orders whose beans or gift were never confirmed. Returns how many are now complete. */
    public int retryPending() {
        List<Order> pending = orderMapper.selectList(new LambdaQueryWrapper<Order>()
                .eq(Order::getStatus, PICKED_UP.name())
                .and(w -> w.isNull(Order::getBeansEarned).or().eq(Order::getGiftState, GIFT_PENDING))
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

    // ---------------------------------------------------------------- beans

    private boolean creditBeans(Order order) {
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

    // ---------------------------------------------------------------- gift coupon (BR-23)

    private boolean giveGift(Order order) {
        OfferGiftDTO gift = assembler.readGift(order.getGift());
        if (gift == null) {
            return settleGift(order, GIFT_SKIPPED, null);
        }
        GrantRequest request = new GrantRequest(order.getUserId(), "offer:" + order.getOrderNo(),
                "OFFER:" + gift.getOfferCode(), 0, gift.getCouponCode(), gift.getDiscount(), gift.getMinSpend(),
                gift.getValidDays());
        GrantDTO granted;
        try {
            granted = Remote.call("service-user", () -> rewardsClient.grant(request));
        } catch (BizException e) {
            if (e.getCode() == ResultCode.SERVICE_UNAVAILABLE.getCode()) {
                log.warn("Order {}: gift coupon {} not issued yet ({}); the retry job will try again",
                        order.getOrderNo(), gift.getCouponCode(), e.getMessage());
                return false;
            }
            // Not a member (1015), a frozen account (1001) or not a customer (403): the gift is not for them.
            log.info("Order {}: no gift coupon {} for user {} ({})", order.getOrderNo(), gift.getCouponCode(),
                    order.getUserId(), e.getMessage());
            return settleGift(order, GIFT_SKIPPED, null);
        } catch (RuntimeException e) {
            log.warn("Order {}: gift coupon {} not issued yet ({}); the retry job will try again",
                    order.getOrderNo(), gift.getCouponCode(), e.getMessage());
            return false;
        }
        Long couponId = granted == null || granted.getCoupon() == null ? null : granted.getCoupon().getId();
        log.info("Order {}: gift coupon {} (id {}) issued to user {} for {}{}", order.getOrderNo(),
                gift.getCouponCode(), couponId, order.getUserId(), gift.getOfferCode(),
                granted != null && granted.isRepeated() ? " (already issued, confirmed now)" : "");
        return settleGift(order, GIFT_GIVEN, couponId);
    }

    private boolean settleGift(Order order, String state, Long couponId) {
        orderMapper.update(null, new LambdaUpdateWrapper<Order>()
                .eq(Order::getOrderNo, order.getOrderNo())
                .eq(Order::getGiftState, GIFT_PENDING)
                .set(Order::getGiftState, state)
                .set(Order::getGiftCouponId, couponId));
        return true;
    }
}
