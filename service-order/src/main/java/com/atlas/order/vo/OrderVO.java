package com.atlas.order.vo;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record OrderVO(String orderNo, Long userId, String status,
                      BigDecimal totalAmount, BigDecimal discountAmount, BigDecimal payAmount,
                      Long couponId, String pickupCode,
                      LocalDateTime createTime, LocalDateTime payTime,
                      List<OrderItemVO> items) {
}
