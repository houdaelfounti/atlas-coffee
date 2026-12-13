package com.atlas.user.vo;

import com.atlas.common.dto.LocalizedText;

import java.math.BigDecimal;

/** One entry of the rewards catalogue: what it costs in beans and the coupon it creates. */
public record RewardVO(String code, LocalizedText name, int cost, BigDecimal discount, BigDecimal minSpend,
                       int validDays) {
}
