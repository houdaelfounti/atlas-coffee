package com.atlas.order.service.impl;

import com.atlas.common.dto.OrderItemRequest;
import com.atlas.common.enums.OrderStatus;
import com.atlas.common.exception.BizException;
import com.atlas.common.result.ResultCode;
import com.atlas.order.client.CouponClient;
import com.atlas.order.client.MenuClient;
import com.atlas.order.client.Remote;
import com.atlas.order.client.UserClient;
import com.atlas.order.config.OrderProperties;
import com.atlas.order.entity.Order;
import com.atlas.order.mapper.OrderMapper;
import com.atlas.order.service.OrderLifecycleService;
import com.atlas.order.service.support.BeanBoost;
import com.atlas.order.service.support.FlashReleaser;
import com.atlas.order.service.support.OrderAssembler;
import com.atlas.order.service.support.RewardsCreditor;
import com.atlas.order.vo.OrderVO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import static com.atlas.common.enums.OrderStatus.*;

/**
 * Every state change is ONE conditional UPDATE ("... WHERE status = expected"). Whoever changes the row
 * owns the transition; everyone else gets 0 rows. That makes concurrent pay/cancel/timeout safe and
 * guarantees stock and coupon are restored at most once per order (BR-12).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OrderLifecycleServiceImpl implements OrderLifecycleService {

    private static final String SERVICE_USER = "service-user";
    private static final String SERVICE_MENU = "service-menu";
    private static final int PICKUP_CODE_ATTEMPTS = 20;

    private final OrderMapper orderMapper;
    private final UserClient userClient;
    private final CouponClient couponClient;
    private final MenuClient menuClient;
    private final OrderProperties orderProperties;
    private final OrderAssembler assembler;
    private final RewardsCreditor rewardsCreditor;
    private final BeanBoost beanBoost;
    private final FlashReleaser flashReleaser;

    // ---------------------------------------------------------------- customer

    @Override
    public OrderVO pay(String orderNo, Long userId) {
        Order order = loadOwned(orderNo, userId);
        if (!CREATED.name().equals(order.getStatus())) {
            throw new BizException(ResultCode.ORDER_STATUS_INVALID, "Only unpaid orders can be paid (order is " + order.getStatus() + ")");
        }
        if (isExpired(order)) {
            // The timeout job hasn't reached it yet; cancel it now instead of accepting late payment.
            cancelAndRestore(order, "payment attempted after the " + payMinutes(order) + " min timeout");
            throw new BizException(ResultCode.ORDER_STATUS_INVALID, "This order expired and has been cancelled");
        }

        // Asked before charging: a promotion never blocks or fails a payment (fallback: no boost).
        int boost = beanBoost.forPaymentNow(orderNo);
        BigDecimal amount = order.getPayAmount();
        boolean charged = false;
        if (amount.signum() > 0) {
            // Atomic on the user side; throws INSUFFICIENT_BALANCE (1007) and nothing changes (BR-08).
            Remote.call(SERVICE_USER, () -> userClient.deductBalance(userId, amount));
            charged = true;
        }
        try {
            String code = markPaid(order, boost);
            log.info("Order {} PAID: {} charged to user {}, pickup code {}{}", orderNo, amount, userId, code,
                    boost > 100 ? ", event bean boost " + boost + "%" : "");
            return assembler.toVO(find(orderNo));
        } catch (RuntimeException e) {
            // Lost a race (second pay click, or the timeout cancelled it meanwhile): give the money back.
            if (charged && returnPayment(userId, amount, orderNo)) {
                log.warn("Compensation: returned {} to user {} for order {}", amount, userId, orderNo);
            }
            throw e;
        }
    }

    @Override
    public OrderVO cancel(String orderNo, Long userId) {
        Order order = loadOwned(orderNo, userId);
        if (!cancelAndRestore(order, "cancelled by the customer")) {
            throw new BizException(ResultCode.ORDER_STATUS_INVALID, "Only unpaid orders can be cancelled (order is " + order.getStatus() + ")");
        }
        return assembler.toVO(find(orderNo));
    }

    @Override
    public OrderVO refund(String orderNo, Long userId) {
        Order order = loadOwned(orderNo, userId);
        if (!refundAndRestore(order)) {
            String status = find(orderNo).getStatus();
            if (PREPARING.name().equals(status) || READY.name().equals(status)) {
                throw new BizException(ResultCode.ORDER_ALREADY_STARTED);
            }
            throw new BizException(ResultCode.ORDER_STATUS_INVALID,
                    "Only paid orders the barista has not started can be refunded (order is " + status + ")");
        }
        return assembler.toVO(find(orderNo));
    }

    /** BR-09, and BR-33 for flash-drop orders, which have a shorter payment window. */
    @Override
    public int cancelExpired() {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime deadline = now.minusMinutes(orderProperties.payMinutes(false));
        LocalDateTime flashDeadline = now.minusMinutes(orderProperties.payMinutes(true));
        List<Order> expired = orderMapper.selectList(new LambdaQueryWrapper<Order>()
                .eq(Order::getStatus, CREATED.name())
                .and(w -> w.lt(Order::getCreateTime, deadline)
                        .or(flash -> flash.isNotNull(Order::getFlashDrop).lt(Order::getCreateTime, flashDeadline))));
        int cancelled = 0;
        for (Order order : expired) {
            if (cancelAndRestore(order, "unpaid for " + payMinutes(order) + " min")) {
                cancelled++;
            }
        }
        return cancelled;
    }

    // ---------------------------------------------------------------- barista

    @Override
    public List<OrderVO> queue() {
        return assembler.toVOs(orderMapper.selectList(new LambdaQueryWrapper<Order>()
                        .in(Order::getStatus, PAID.name(), PREPARING.name(), READY.name())
                        .orderByAsc(Order::getPayTime)))
                .stream().map(OrderVO::withoutPickupCode).toList();
    }

    @Override
    public OrderVO prepare(String orderNo) {
        return transition(orderNo, PAID, PREPARING, Order::getPrepareTime);
    }

    @Override
    public OrderVO ready(String orderNo) {
        return transition(orderNo, PREPARING, READY, Order::getReadyTime);
    }

    @Override
    public OrderVO pickup(String orderNo, String code) {
        Order order = find(orderNo);
        if (order == null) {
            throw new BizException(ResultCode.NOT_FOUND, "Order not found");
        }
        if (!READY.name().equals(order.getStatus())) {
            throw wrongStatus(order.getStatus(), READY);
        }
        if (!code.equals(order.getPickupCode())) {
            log.warn("Order {}: wrong pickup code entered", orderNo);
            throw new BizException(ResultCode.PICKUP_CODE_WRONG);
        }
        // The code is released (set to NULL) so it can be issued again; the unique index only covers active orders.
        LocalDateTime now = LocalDateTime.now();
        int updated = orderMapper.update(null, new LambdaUpdateWrapper<Order>()
                .eq(Order::getOrderNo, orderNo)
                .eq(Order::getStatus, READY.name())
                .eq(Order::getPickupCode, code)
                .set(Order::getStatus, PICKED_UP.name())
                .set(Order::getPickupCode, null)
                .set(Order::getPickupTime, now)
                .set(Order::getUpdateTime, now));
        if (updated == 0) {
            throw new BizException(ResultCode.ORDER_STATUS_INVALID, "Order was already picked up");
        }
        log.info("Order {} READY -> PICKED_UP (code {} verified)", orderNo, code);
        // Atlas Rewards (BR-13, BR-16): best effort; a failure is retried by RewardsRetryJob.
        rewardsCreditor.credit(find(orderNo));
        return assembler.toVO(find(orderNo)).withoutPickupCode();
    }

    // ---------------------------------------------------------------- state changes

    /**
     * CREATED -> CANCELLED, then restore stock and coupon. The conditional update is the guard (BR-12):
     * if it changes 0 rows, someone else (pay, another cancel, the timeout job) got there first and
     * nothing is restored. Returns whether this call did the cancellation.
     */
    private boolean cancelAndRestore(Order order, String reason) {
        int updated = orderMapper.update(null, new LambdaUpdateWrapper<Order>()
                .eq(Order::getOrderNo, order.getOrderNo())
                .eq(Order::getStatus, CREATED.name())
                .set(Order::getStatus, CANCELLED.name())
                .set(Order::getUpdateTime, LocalDateTime.now()));
        if (updated == 0) {
            return false;
        }
        restoreCouponAndStock(order);
        log.info("Order {} CREATED -> CANCELLED ({}): stock{} restored{}",
                order.getOrderNo(), reason, order.getCouponId() != null ? " and coupon " + order.getCouponId() : "",
                order.getFlashDrop() != null ? ", flash cup returned" : "");
        return true;
    }

    /**
     * PAID -> REFUNDED, then the payment, coupon and stock go back. Same guard as cancel (BR-12): the barista's
     * "prepare" is also a conditional update on status PAID, so when both arrive together exactly one of them
     * changes the row and the other changes nothing. The pickup code is released.
     */
    private boolean refundAndRestore(Order order) {
        LocalDateTime now = LocalDateTime.now();
        int updated = orderMapper.update(null, new LambdaUpdateWrapper<Order>()
                .eq(Order::getOrderNo, order.getOrderNo())
                .eq(Order::getStatus, PAID.name())
                .set(Order::getStatus, REFUNDED.name())
                .set(Order::getPickupCode, null)
                .set(Order::getRefundTime, now)
                .set(Order::getUpdateTime, now));
        if (updated == 0) {
            return false;
        }
        BigDecimal amount = order.getPayAmount();
        if (amount.signum() > 0) {
            returnPayment(order.getUserId(), amount, order.getOrderNo());
        }
        restoreCouponAndStock(order);
        log.info("Order {} PAID -> REFUNDED (cancelled before preparation): {} back to user {}, stock{} restored",
                order.getOrderNo(), amount, order.getUserId(),
                order.getCouponId() != null ? " and coupon " + order.getCouponId() : "");
        return true;
    }

    /**
     * Compensation shared by cancel and refund. A failure is logged loudly; the status change stands. A flash
     * order's cup also goes back to its drop (BR-34), retried later if service-flash is unreachable.
     */
    private void restoreCouponAndStock(Order order) {
        List<OrderItemRequest> lines = assembler.stockLines(assembler.items(order));
        Long couponId = order.getCouponId();
        if (couponId != null) {
            try {
                Remote.call(SERVICE_USER, () -> couponClient.restore(couponId));
            } catch (RuntimeException e) {
                log.error("COMPENSATION FAILED: order {} closed but coupon {} not restored: {}",
                        order.getOrderNo(), couponId, e.getMessage());
            }
        }
        try {
            Remote.call(SERVICE_MENU, () -> menuClient.restoreStock(lines));
        } catch (RuntimeException e) {
            log.error("COMPENSATION FAILED: order {} closed but stock not restored: {}",
                    order.getOrderNo(), e.getMessage());
        }
        flashReleaser.release(order);
    }

    /** CREATED -> PAID with a fresh pickup code. A duplicate code hits the unique index, so try another. */
    private String markPaid(Order order, int boost) {
        for (int attempt = 0; attempt < PICKUP_CODE_ATTEMPTS; attempt++) {
            String code = randomPickupCode();
            LocalDateTime now = LocalDateTime.now();
            try {
                int updated = orderMapper.update(null, new LambdaUpdateWrapper<Order>()
                        .eq(Order::getOrderNo, order.getOrderNo())
                        .eq(Order::getStatus, CREATED.name())
                        .set(Order::getStatus, PAID.name())
                        .set(Order::getPickupCode, code)
                        .set(Order::getPayTime, now)
                        .set(Order::getBeanBoost, boost)
                        .set(Order::getUpdateTime, now));
                if (updated == 0) {
                    throw new BizException(ResultCode.ORDER_STATUS_INVALID, "Order is no longer awaiting payment");
                }
                return code;
            } catch (DuplicateKeyException e) {
                log.debug("Pickup code {} already in use, drawing another", code);
            }
        }
        throw new BizException(ResultCode.SERVICE_UNAVAILABLE, "Could not issue a pickup code, please try again");
    }

    /**
     * Barista steps: one conditional update that also stamps when the step happened. A wrong current status
     * gives ORDER_STATUS_INVALID, or ORDER_REFUNDED when the customer cancelled first.
     */
    private OrderVO transition(String orderNo, OrderStatus from, OrderStatus to, SFunction<Order, LocalDateTime> stepTime) {
        LocalDateTime now = LocalDateTime.now();
        int updated = orderMapper.update(null, new LambdaUpdateWrapper<Order>()
                .eq(Order::getOrderNo, orderNo)
                .eq(Order::getStatus, from.name())
                .set(Order::getStatus, to.name())
                .set(stepTime, now)
                .set(Order::getUpdateTime, now));
        Order order = find(orderNo);
        if (order == null) {
            throw new BizException(ResultCode.NOT_FOUND, "Order not found");
        }
        if (updated == 0) {
            throw wrongStatus(order.getStatus(), from);
        }
        log.info("Order {} {} -> {}", orderNo, from, to);
        return assembler.toVO(order).withoutPickupCode();
    }

    private BizException wrongStatus(String actual, OrderStatus expected) {
        if (REFUNDED.name().equals(actual)) {
            return new BizException(ResultCode.ORDER_REFUNDED);
        }
        return new BizException(ResultCode.ORDER_STATUS_INVALID, "Order is " + actual + ", expected " + expected);
    }

    // ---------------------------------------------------------------- helpers

    /** Puts money back in the wallet. Returns false (and logs) if service-user could not be reached. */
    private boolean returnPayment(Long userId, BigDecimal amount, String orderNo) {
        try {
            Remote.call(SERVICE_USER, () -> userClient.restoreBalance(userId, amount));
            return true;
        } catch (RuntimeException e) {
            log.error("COMPENSATION FAILED: {} not returned to user {} for order {}: {}",
                    amount, userId, orderNo, e.getMessage());
            return false;
        }
    }

    private boolean isExpired(Order order) {
        return order.getCreateTime().isBefore(LocalDateTime.now().minusMinutes(payMinutes(order)));
    }

    private int payMinutes(Order order) {
        return orderProperties.payMinutes(order.getFlashDrop() != null);
    }

    private String randomPickupCode() {
        int length = orderProperties.getPickupCodeLength();
        int bound = (int) Math.pow(10, length);
        return String.format("%0" + length + "d", ThreadLocalRandom.current().nextInt(bound));
    }

    private Order find(String orderNo) {
        return orderMapper.selectOne(new LambdaQueryWrapper<Order>().eq(Order::getOrderNo, orderNo));
    }

    /** Someone else's order looks like a missing one. */
    private Order loadOwned(String orderNo, Long userId) {
        Order order = find(orderNo);
        if (order == null || !order.getUserId().equals(userId)) {
            throw new BizException(ResultCode.NOT_FOUND, "Order not found");
        }
        return order;
    }
}
