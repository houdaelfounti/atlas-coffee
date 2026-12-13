package com.atlas.user.vo;

import com.atlas.common.dto.CouponDTO;

/** The coupon a redemption created and the beans left afterwards. */
public record RedeemVO(CouponDTO coupon, int beans) {
}
