package com.atlas.user.rewards;

import com.atlas.user.config.RewardsProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * The deterministic part of Atlas Rewards, kept free of database access so it is easy to test and to
 * explain: the same payment at the same level always earns the same beans.
 */
@Component
@RequiredArgsConstructor
public class RewardsRules {

    private final RewardsProperties properties;

    /** BR-14: Gold from goldThreshold beans earned from orders in the qualifying window, else Green. */
    public MemberLevel level(int qualifyingBeans) {
        return qualifyingBeans >= properties.getGoldThreshold() ? MemberLevel.GOLD : MemberLevel.GREEN;
    }

    /** 100 for Green, 100 + goldBonusPercent for Gold. */
    public int earnPercent(MemberLevel level) {
        return level == MemberLevel.GOLD ? 100 + properties.getGoldBonusPercent() : 100;
    }

    /**
     * BR-13: one bean per whole yuan paid, then the level's percentage, both rounded down.
     * ¥33.90 paid earns 33 beans at Green and 39 at Gold (33 x 120% = 39.6). Coupons lower the amount
     * paid, so they lower the beans too; a fully discounted order earns nothing.
     */
    public int beansFor(BigDecimal paid, MemberLevel level) {
        return beansFor(paid, level, 100);
    }

    /**
     * With an event's boost on top (BR-19): 200 doubles the beans. The level's and the event's percentages
     * multiply and the result is rounded down once: ¥33.90 on a double-beans day is 66 at Green, 79 at Gold.
     */
    public int beansFor(BigDecimal paid, MemberLevel level, int boostPercent) {
        if (paid == null || paid.signum() <= 0) {
            return 0;
        }
        long base = paid.setScale(0, RoundingMode.DOWN).longValueExact();
        return (int) (base * earnPercent(level) * boostPercent / 10_000);
    }

    /** Beans still to earn for Gold; 0 when already there. */
    public int beansToGold(int qualifyingBeans) {
        return Math.max(0, properties.getGoldThreshold() - qualifyingBeans);
    }
}
