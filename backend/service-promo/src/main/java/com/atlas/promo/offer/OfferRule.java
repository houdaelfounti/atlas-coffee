package com.atlas.promo.offer;

import com.atlas.common.dto.LocalizedText;
import com.atlas.promo.config.PromoProperties.Pick;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

/**
 * One offer from the configuration, checked by {@link OfferCatalog} and ready to apply. Immutable: a Nacos
 * change produces new rules on the next request instead of changing these.
 *
 * @param amountOff COMBO: fixed amount off each set (may be zero when the slots give a percentage).
 * @param gift      GIFT only: the coupon a member gets at pickup.
 */
public record OfferRule(String key, String code, Kind kind, int sort, LocalizedText name, LocalizedText description,
                        int fromHour, int toHour, BigDecimal amountOff, int percentOff, int maxPerOrder,
                        List<SlotRule> slots, GiftRule gift, List<Pick> suggestion) {

    public enum Kind { COMBO, GIFT }

    /** Applies at this hour of the day (store time): from inclusive, to exclusive. */
    public boolean appliesAt(int hour) {
        return hour >= fromHour && hour < toHour;
    }

    /** {@code count} items from {@code items}, each {@code percentOff} percent off. */
    public record SlotRule(ItemSet items, int count, int percentOff) {
    }

    /** Menu items a slot accepts: any item of these categories, plus these item ids. */
    public record ItemSet(String key, LocalizedText label, Set<String> categories, Set<Long> ids) {

        public boolean contains(Long drinkId, String category) {
            return ids.contains(drinkId) || (category != null && categories.contains(category));
        }
    }

    public record GiftRule(String couponCode, LocalizedText couponName, BigDecimal discount, BigDecimal minSpend,
                           int validDays) {
    }
}
