package com.atlas.order.vo;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * @param payDeadline only for CREATED orders: when the timeout job cancels the order if it is still unpaid
 *                    (createTime + atlas.order.timeout-minutes); null otherwise.
 */
public record OrderVO(String orderNo, Long userId, String status,
                      BigDecimal totalAmount, BigDecimal discountAmount, BigDecimal payAmount,
                      Long couponId, String pickupCode,
                      LocalDateTime createTime, LocalDateTime payTime, LocalDateTime payDeadline,
                      List<OrderItemVO> items) {
}
