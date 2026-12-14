package com.atlas.order.vo;

import com.atlas.common.dto.AppliedOfferDTO;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * @param pickupCode  only for the customer who owns the order; staff never receive it, so the hand-over
 *                    really depends on the customer showing it (BR-11).
 * @param payDeadline only for CREATED orders: when the timeout job cancels the order if it is still unpaid
 *                    (createTime + atlas.order.timeout-minutes); null otherwise.
 * @param progress    only for PAID and PREPARING orders in single-order answers: place in the queue and
 *                    the wait estimate; null otherwise.
 * @param beansEarned Atlas Rewards beans credited at pickup; null before pickup or while not confirmed.
 * @param beanBoost   event bonus recorded at payment, e.g. 200 on a double-beans day; null before payment.
 * @param offerDiscount taken off by combos (BR-20), before the coupon's {@code discountAmount}:
 *                    payAmount = totalAmount - offerDiscount - discountAmount.
 * @param offers      the combos applied, for the receipt; empty when none.
 * @param gift        the coupon the order earns for the next visit, or null.
 * @param flash       a flash-drop order: one cup at the drop price, paid within atlas.order.flash-pay-minutes.
 */
public record OrderVO(String orderNo, Long userId, String status,
                      BigDecimal totalAmount, BigDecimal offerDiscount, BigDecimal discountAmount, BigDecimal payAmount,
                      Long couponId, String pickupCode,
                      LocalDateTime createTime, LocalDateTime payTime, LocalDateTime payDeadline,
                      LocalDateTime prepareTime, LocalDateTime readyTime, LocalDateTime pickupTime,
                      LocalDateTime refundTime, Integer beansEarned, Integer beanBoost,
                      List<AppliedOfferDTO> offers, OrderGiftVO gift, boolean flash,
                      OrderProgressVO progress,
                      List<OrderItemVO> items) {

    /** The same order as staff see it: without the pickup code. */
    public OrderVO withoutPickupCode() {
        return new OrderVO(orderNo, userId, status, totalAmount, offerDiscount, discountAmount, payAmount, couponId,
                null, createTime, payTime, payDeadline, prepareTime, readyTime, pickupTime, refundTime, beansEarned,
                beanBoost, offers, gift, flash, progress, items);
    }
}
