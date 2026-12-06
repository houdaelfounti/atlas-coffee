package com.atlas.order.vo;

import java.math.BigDecimal;

/**
 * The aggregated answer of POST /order/place: data from three services in one object
 * (order + items from service-order, user from service-user, coupon from service-user's coupons;
 * prices were taken from service-menu).
 */
public record PlaceOrderVO(OrderVO order, UserSummary user, CouponSummary coupon) {

    public record UserSummary(Long id, String username, BigDecimal walletBalance) {
    }

    /** Null when no coupon was used. */
    public record CouponSummary(Long id, String code, BigDecimal discountAmount) {
    }
}
