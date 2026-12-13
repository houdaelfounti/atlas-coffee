package com.atlas.promo.offer;

import com.atlas.common.dto.LocalizedText;
import com.atlas.promo.config.PromoProperties;
import com.atlas.promo.config.PromoProperties.CouponSpec;
import com.atlas.promo.config.PromoProperties.ItemGroup;
import com.atlas.promo.config.PromoProperties.Offer;
import com.atlas.promo.config.PromoProperties.Slot;
import com.atlas.promo.offer.OfferRule.GiftRule;
import com.atlas.promo.offer.OfferRule.ItemSet;
import com.atlas.promo.offer.OfferRule.Kind;
import com.atlas.promo.offer.OfferRule.SlotRule;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.context.scope.refresh.RefreshScopeRefreshedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * The offers, read fresh from the configuration on every call, like the event calendar: a change published
 * in Nacos (service-promo.yaml, e.g. atlas.promo.offers.study.amount-off) applies to the next cart or order.
 * An offer with a mistake in it is logged once and left out; the others keep working.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OfferCatalog {

    private static final int MAX_COUNT = 10;

    private final PromoProperties properties;
    private final Clock clock;

    private String lastSummary;
    /** Configuration problems already logged, so a broken offer is reported once, not on every request. */
    private final Set<String> reported = ConcurrentHashMap.newKeySet();

    /** Every valid, enabled offer, in display order, whatever the hour. */
    public List<OfferRule> offers() {
        Map<String, ItemSet> groups = itemSets();
        List<OfferRule> result = new ArrayList<>();
        properties.getOffers().forEach((key, offer) -> {
            if (offer != null && offer.isEnabled()) {
                parse(key, offer, groups).ifPresent(result::add);
            }
        });
        result.sort(Comparator.comparingInt(OfferRule::sort).thenComparing(OfferRule::key));
        return result;
    }

    /** The offers that apply at this moment (their hours, store time). */
    public List<OfferRule> activeNow() {
        int hour = hourNow();
        return offers().stream().filter(o -> o.appliesAt(hour)).toList();
    }

    public int hourNow() {
        return LocalTime.ofInstant(clock.instant(), ZoneId.of(properties.getZone())).getHour();
    }

    // ---------------------------------------------------------------- demo evidence

    @PostConstruct
    public void init() {
        lastSummary = summary();
        log.info("Offers: {}", lastSummary);
    }

    @EventListener(RefreshScopeRefreshedEvent.class)
    public synchronized void onConfigRefresh() {
        reported.clear();
        String summary = summary();
        if (!summary.equals(lastSummary)) {
            log.info("Offers changed from Nacos Config: {} -> {}", lastSummary, summary);
            lastSummary = summary;
        }
    }

    private String summary() {
        List<OfferRule> offers = offers();
        if (offers.isEmpty()) {
            return "no offers";
        }
        return offers.stream().map(OfferCatalog::describe).collect(Collectors.joining("; "));
    }

    static String describe(OfferRule o) {
        StringBuilder s = new StringBuilder(o.code());
        if (o.fromHour() != 0 || o.toHour() != 24) {
            s.append(' ').append(o.fromHour()).append('-').append(o.toHour()).append('h');
        }
        if (o.kind() == Kind.GIFT) {
            return s.append(" gift ").append(o.gift().couponCode()).toString();
        }
        if (o.amountOff().signum() > 0) {
            s.append(" ¥").append(o.amountOff().stripTrailingZeros().toPlainString()).append(" off");
        }
        if (o.percentOff() > 0 && o.slots().stream().allMatch(slot -> slot.percentOff() == o.percentOff())) {
            s.append(' ').append(o.percentOff()).append("% off the set");
        } else {
            o.slots().stream().filter(slot -> slot.percentOff() > 0)
                    .forEach(slot -> s.append(' ').append(slot.percentOff()).append("% off ").append(slot.items().key()));
        }
        if (o.maxPerOrder() > 1) {
            s.append(" (up to ").append(o.maxPerOrder()).append(" per order)");
        }
        return s.toString();
    }

    // ---------------------------------------------------------------- parsing

    private Map<String, ItemSet> itemSets() {
        Map<String, ItemSet> sets = new LinkedHashMap<>();
        properties.getItemGroups().forEach((key, g) -> {
            if (g == null || (g.getCategories().isEmpty() && g.getIds().isEmpty())) {
                problem("Item group " + key + " ignored: it lists no categories and no ids");
                return;
            }
            Set<String> categories = g.getCategories().stream()
                    .filter(StringUtils::hasText)
                    .map(c -> c.trim().toUpperCase(Locale.ROOT))
                    .collect(Collectors.toCollection(LinkedHashSet::new));
            sets.put(key, new ItemSet(key, label(key, g), Set.copyOf(categories), Set.copyOf(g.getIds())));
        });
        return sets;
    }

    private static LocalizedText label(String key, ItemGroup g) {
        String en = StringUtils.hasText(g.getLabelEn()) ? g.getLabelEn() : key;
        return new LocalizedText(en, StringUtils.hasText(g.getLabelZh()) ? g.getLabelZh() : en);
    }

    private Optional<OfferRule> parse(String key, Offer o, Map<String, ItemSet> groups) {
        String where = "Offer " + key + " ignored: ";
        Kind kind;
        try {
            kind = Kind.valueOf(String.valueOf(o.getKind()).trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return problem(where + "kind must be COMBO or GIFT, not " + o.getKind());
        }
        if (!StringUtils.hasText(o.getNameEn()) || !StringUtils.hasText(o.getNameZh())) {
            return problem(where + "it needs name-en and name-zh");
        }
        if (o.getFromHour() < 0 || o.getToHour() > 24 || o.getFromHour() >= o.getToHour()) {
            return problem(where + "hours must satisfy 0 <= from-hour < to-hour <= 24");
        }
        if (o.getSlots().isEmpty()) {
            return problem(where + "it has no slots");
        }
        List<SlotRule> slots = new ArrayList<>();
        for (Slot slot : o.getSlots()) {
            ItemSet items = slot == null ? null : groups.get(slot.getGroup());
            if (items == null) {
                return problem(where + "unknown item group " + (slot == null ? null : slot.getGroup()));
            }
            int percent = slot.getPercentOff() != null ? slot.getPercentOff() : o.getPercentOff();
            if (slot.getCount() < 1 || slot.getCount() > MAX_COUNT || percent < 0 || percent > 100) {
                return problem(where + "a slot needs a count of 1 to " + MAX_COUNT + " and a percent-off of 0 to 100");
            }
            slots.add(new SlotRule(items, slot.getCount(), kind == Kind.GIFT ? 0 : percent));
        }

        BigDecimal amountOff = o.getAmountOff() == null ? BigDecimal.ZERO : o.getAmountOff();
        GiftRule gift = null;
        if (kind == Kind.COMBO) {
            if (amountOff.signum() < 0 || o.getMaxPerOrder() < 1 || o.getMaxPerOrder() > MAX_COUNT) {
                return problem(where + "amount-off must not be negative and max-per-order must be 1 to " + MAX_COUNT);
            }
            if (amountOff.signum() == 0 && slots.stream().allMatch(s -> s.percentOff() == 0)) {
                return problem(where + "it takes nothing off (set amount-off or percent-off)");
            }
        } else {
            CouponSpec coupon = StringUtils.hasText(o.getGiftCoupon()) ? properties.getCoupons().get(o.getGiftCoupon()) : null;
            if (coupon == null || coupon.getDiscount() == null || coupon.getDiscount().signum() <= 0
                    || coupon.getValidDays() <= 0) {
                return problem(where + "gift-coupon " + o.getGiftCoupon() + " is not defined under atlas.promo.coupons");
            }
            gift = new GiftRule(o.getGiftCoupon(), new LocalizedText(coupon.getNameEn(), coupon.getNameZh()),
                    coupon.getDiscount(), coupon.getMinSpend() == null ? BigDecimal.ZERO : coupon.getMinSpend(),
                    coupon.getValidDays());
        }

        String code = key.trim().toUpperCase(Locale.ROOT).replace('-', '_');
        return Optional.of(new OfferRule(key, code, kind, o.getSort(),
                new LocalizedText(o.getNameEn(), o.getNameZh()),
                new LocalizedText(o.getDescEn(), StringUtils.hasText(o.getDescZh()) ? o.getDescZh() : o.getDescEn()),
                o.getFromHour(), o.getToHour(), amountOff, o.getPercentOff(),
                kind == Kind.COMBO ? o.getMaxPerOrder() : 1, List.copyOf(slots), gift,
                List.copyOf(o.getSuggestion().stream().filter(p -> p != null && p.getDrinkId() != null).toList())));
    }

    private <T> Optional<T> problem(String message) {
        if (reported.add(message)) {
            log.error(message);
        }
        return Optional.empty();
    }
}
