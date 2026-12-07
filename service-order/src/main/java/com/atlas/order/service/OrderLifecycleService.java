package com.atlas.order.service;

import com.atlas.order.vo.OrderVO;

import java.util.List;

/**
 * Everything after placement: CREATED -> PAID -> PREPARING -> READY -> PICKED_UP, CREATED -> CANCELLED,
 * or PAID -> REFUNDED. Answers to staff never contain the pickup code.
 */
public interface OrderLifecycleService {

    /** Customer pays from the wallet (BR-08) and receives a pickup code (BR-11). */
    OrderVO pay(String orderNo, Long userId);

    /** Customer cancels an unpaid order (BR-10); stock and coupon come back exactly once (BR-12). */
    OrderVO cancel(String orderNo, Long userId);

    /**
     * Customer cancels a paid order before the barista starts it (BR-10): the payment, coupon and stock
     * come back exactly once (BR-12). Once the order is PREPARING it can no longer be refunded.
     */
    OrderVO refund(String orderNo, Long userId);

    /** Cancels every CREATED order older than the timeout (BR-09). Returns how many were cancelled. */
    int cancelExpired();

    /** Barista view: paid orders not yet picked up, oldest payment first. */
    List<OrderVO> queue();

    OrderVO prepare(String orderNo);

    OrderVO ready(String orderNo);

    /** Hand-over requires the code the customer shows (BR-11). */
    OrderVO pickup(String orderNo, String code);
}
