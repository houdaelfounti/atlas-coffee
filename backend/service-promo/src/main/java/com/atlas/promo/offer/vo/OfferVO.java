package com.atlas.promo.offer.vo;

import com.atlas.common.dto.LocalizedText;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * An offer as the menu shows it. {@code benefit} is a short label such as "¥6 off" / "立减¥6", built from the
 * numbers so it follows a Nacos change. {@code suggestion} is a ready-made set for the "Add the set" button;
 * its prices still come from service-menu when the cart is quoted.
 */
public record OfferVO(String code, String kind, LocalizedText name, LocalizedText description, LocalizedText benefit,
                      int fromHour, int toHour, boolean availableNow, boolean membersOnly, int maxPerOrder,
                      List<SlotVO> slots, GiftVO gift, List<PickVO> suggestion) {

    public record SlotVO(LocalizedText label, int count, int percentOff) {
    }

    public record GiftVO(String couponCode, LocalizedText couponName, BigDecimal discount, BigDecimal minSpend,
                         int validDays) {
    }

    public record PickVO(Long drinkId, int quantity, Map<String, String> options) {
    }
}
