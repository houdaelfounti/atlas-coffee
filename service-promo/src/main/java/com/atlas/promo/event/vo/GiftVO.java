package com.atlas.promo.event.vo;

import com.atlas.common.dto.LocalizedText;

import java.math.BigDecimal;

/** What a door gives: bonus beans, a coupon, or both (coupon fields are null when there is none). */
public record GiftVO(int beans, String couponCode, LocalizedText couponName, BigDecimal discount,
                     BigDecimal minSpend, Integer validDays) {
}
