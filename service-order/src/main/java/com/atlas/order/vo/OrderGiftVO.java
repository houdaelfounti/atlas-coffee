package com.atlas.order.vo;

import com.atlas.common.dto.LocalizedText;

import java.math.BigDecimal;

/**
 * The coupon an order earns for the next visit (e.g. Bring a Friend). {@code state}: PENDING until pickup
 * (or while service-user is unreachable), GIVEN once issued, SKIPPED when the customer is not a member.
 */
public record OrderGiftVO(String offerCode, LocalizedText offerName, LocalizedText couponName, BigDecimal discount,
                          BigDecimal minSpend, int validDays, String state) {
}
