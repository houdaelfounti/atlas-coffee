package com.atlas.promo.offer;

import com.atlas.common.dto.AppliedOfferDTO;
import com.atlas.common.dto.LocalizedText;
import com.atlas.common.dto.OfferGiftDTO;
import com.atlas.common.dto.OfferHintDTO;
import com.atlas.common.dto.OfferLine;
import com.atlas.common.dto.OfferQuoteDTO;
import com.atlas.promo.offer.OfferRule.GiftRule;
import com.atlas.promo.offer.OfferRule.Kind;
import com.atlas.promo.offer.OfferRule.SlotRule;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Applies offers to priced lines (BR-20). Pure: no Spring, no clock, no I/O, so the tests drive it directly.
 * <ul>
 *   <li>Each item counts towards at most one combo. The search tries every multiset of combo sets the order
 *       allows (each combo up to its maxPerOrder) and keeps the one that takes the most off for the customer;
 *       on a tie the combos listed first win. Orders hold at most 20 items, so this is small; a step limit
 *       guards against a configuration with many combos.</li>
 *   <li>Within one set, a slot with a discount takes the dearest matching items (more off for the customer),
 *       a slot without one takes the cheapest (keeping dearer items for other sets).</li>
 *   <li>A set never takes off more than its items cost. Amounts are rounded once per set, half up.</li>
 *   <li>Gifts don't use items up: the first gift whose slots the whole order fills is earned.</li>
 *   <li>Hints name combos and gifts that the items left over miss by exactly one item.</li>
 * </ul>
 */
public final class OfferEngine {

    static final int MAX_STEPS = 20_000;
    private static final int MAX_HINTS = 2;
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);

    private OfferEngine() {
    }

    /** {@code offers}: the offers that apply right now (hours already checked), in display order. */
    public static OfferQuoteDTO quote(List<OfferRule> offers, List<OfferLine> lines) {
        List<Unit> units = expand(lines);
        List<OfferRule> combos = offers.stream().filter(o -> o.kind() == Kind.COMBO).toList();
        List<OfferRule> gifts = offers.stream().filter(o -> o.kind() == Kind.GIFT).toList();
        if (units.isEmpty()) {
            return new OfferQuoteDTO(new ArrayList<>(), ZERO, null, new ArrayList<>());
        }

        Plan best = search(combos, 0, units, new int[combos.size()], new int[1]);

        List<Unit> left = new ArrayList<>(units);
        best.applications().forEach(a -> left.removeAll(a.units()));
        List<OfferHintDTO> hints = new ArrayList<>();
        for (OfferRule combo : combos) {
            if (best.applications().stream().noneMatch(a -> a.offer() == combo)) {
                hint(combo, left, hints);
            }
        }

        OfferGiftDTO gift = null;
        for (OfferRule g : gifts) {
            if (shortfall(g, units).missing() == 0) {
                GiftRule r = g.gift();
                gift = new OfferGiftDTO(g.code(), g.name(), r.couponCode(), r.couponName(), r.discount(),
                        r.minSpend(), r.validDays());
                break;
            }
        }
        if (gift == null) {
            gifts.forEach(g -> hint(g, units, hints));
        }

        return new OfferQuoteDTO(summarize(best), best.discount().setScale(2, RoundingMode.HALF_UP), gift,
                new ArrayList<>(hints.subList(0, Math.min(hints.size(), MAX_HINTS))));
    }

    // ---------------------------------------------------------------- search

    private static Plan search(List<OfferRule> combos, int from, List<Unit> pool, int[] used, int[] steps) {
        Plan best = Plan.NONE;
        // Combos are tried in list order and never revisited (from j, not 0): each multiset of sets is
        // explored once instead of once per ordering.
        for (int j = from; j < combos.size(); j++) {
            OfferRule combo = combos.get(j);
            if (used[j] >= combo.maxPerOrder() || ++steps[0] > MAX_STEPS) {
                continue;
            }
            Application app = take(combo, pool);
            if (app == null) {
                continue;
            }
            List<Unit> rest = new ArrayList<>(pool);
            rest.removeAll(app.units());
            used[j]++;
            Plan plan = search(combos, j, rest, used, steps).with(app);
            used[j]--;
            if (plan.discount().compareTo(best.discount()) > 0) {
                best = plan;
            }
        }
        return best;
    }

    /** One set of this combo from the pool, or null when the pool cannot fill every slot. */
    private static Application take(OfferRule combo, List<Unit> pool) {
        List<Unit> left = new ArrayList<>(pool);
        List<Unit> taken = new ArrayList<>();
        BigDecimal value = BigDecimal.ZERO;
        BigDecimal discount = combo.amountOff();
        for (SlotRule slot : combo.slots()) {
            Comparator<Unit> byPrice = Comparator.comparing(Unit::price);
            if (slot.percentOff() > 0) {
                byPrice = byPrice.reversed();
            }
            List<Unit> chosen = left.stream()
                    .filter(u -> slot.items().contains(u.drinkId(), u.category()))
                    .sorted(byPrice.thenComparing(Unit::seq))
                    .limit(slot.count())
                    .toList();
            if (chosen.size() < slot.count()) {
                return null;
            }
            left.removeAll(chosen);
            taken.addAll(chosen);
            for (Unit u : chosen) {
                value = value.add(u.price());
                // price x percent / 100 always terminates: exact until the single rounding below.
                discount = discount.add(u.price().multiply(BigDecimal.valueOf(slot.percentOff())).divide(HUNDRED));
            }
        }
        return new Application(combo, taken, discount.min(value).setScale(2, RoundingMode.HALF_UP));
    }

    // ---------------------------------------------------------------- hints

    private static void hint(OfferRule offer, List<Unit> pool, List<OfferHintDTO> hints) {
        Shortfall s = shortfall(offer, pool);
        if (s.missing() == 1) {
            hints.add(new OfferHintDTO(offer.code(), offer.name(), s.label()));
        }
    }

    /** How many items the pool lacks to fill every slot once, and the label of the last slot short. */
    private static Shortfall shortfall(OfferRule offer, List<Unit> pool) {
        List<Unit> left = new ArrayList<>(pool);
        int missing = 0;
        LocalizedText label = null;
        for (SlotRule slot : offer.slots()) {
            List<Unit> matched = left.stream()
                    .filter(u -> slot.items().contains(u.drinkId(), u.category()))
                    .limit(slot.count())
                    .toList();
            left.removeAll(matched);
            if (matched.size() < slot.count()) {
                missing += slot.count() - matched.size();
                label = slot.items().label();
            }
        }
        return new Shortfall(missing, label);
    }

    // ---------------------------------------------------------------- helpers

    private static List<Unit> expand(List<OfferLine> lines) {
        List<Unit> units = new ArrayList<>();
        if (lines == null) {
            return units;
        }
        for (OfferLine line : lines) {
            for (int i = 0; i < line.getQuantity(); i++) {
                units.add(new Unit(units.size(), line.getDrinkId(), line.getCategory(), line.getUnitPrice()));
            }
        }
        return units;
    }

    private static List<AppliedOfferDTO> summarize(Plan plan) {
        Map<OfferRule, AppliedOfferDTO> byOffer = new LinkedHashMap<>();
        // Sets were found deepest first; list them in the order the combos are configured.
        plan.applications().stream()
                .sorted(Comparator.comparingInt(a -> a.offer().sort()))
                .forEach(a -> byOffer.merge(a.offer(),
                        new AppliedOfferDTO(a.offer().code(), a.offer().name(), 1, a.discount()),
                        (x, y) -> new AppliedOfferDTO(x.getCode(), x.getName(), x.getTimes() + 1,
                                x.getDiscount().add(y.getDiscount()))));
        return new ArrayList<>(byOffer.values());
    }

    /** One item of the order; seq tells two identical cups apart. */
    record Unit(int seq, Long drinkId, String category, BigDecimal price) {
    }

    private record Application(OfferRule offer, List<Unit> units, BigDecimal discount) {
    }

    private record Shortfall(int missing, LocalizedText label) {
    }

    private record Plan(List<Application> applications, BigDecimal discount) {

        static final Plan NONE = new Plan(List.of(), BigDecimal.ZERO);

        Plan with(Application app) {
            List<Application> all = new ArrayList<>(applications);
            all.add(0, app);
            return new Plan(all, discount.add(app.discount()));
        }
    }
}
