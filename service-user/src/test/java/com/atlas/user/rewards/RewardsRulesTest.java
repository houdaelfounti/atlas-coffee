package com.atlas.user.rewards;

import com.atlas.user.config.RewardsProperties;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

/** BR-13 and BR-14 as plain arithmetic: no Spring, no database. */
class RewardsRulesTest {

    private final RewardsRules rules = new RewardsRules(new RewardsProperties());

    @Test
    void oneBeanPerWholeYuanRoundedDown() {
        assertThat(rules.beansFor(new BigDecimal("33.90"), MemberLevel.GREEN)).isEqualTo(33);
        assertThat(rules.beansFor(new BigDecimal("0.99"), MemberLevel.GREEN)).isZero();
        assertThat(rules.beansFor(BigDecimal.ZERO, MemberLevel.GOLD)).isZero();
        assertThat(rules.beansFor(null, MemberLevel.GOLD)).isZero();
    }

    @Test
    void goldEarnsTwentyPercentMoreRoundedDown() {
        // 33 x 120% = 39.6 -> 39
        assertThat(rules.beansFor(new BigDecimal("33.90"), MemberLevel.GOLD)).isEqualTo(39);
        assertThat(rules.beansFor(new BigDecimal("50.00"), MemberLevel.GOLD)).isEqualTo(60);
        assertThat(rules.earnPercent(MemberLevel.GREEN)).isEqualTo(100);
        assertThat(rules.earnPercent(MemberLevel.GOLD)).isEqualTo(120);
    }

    @Test
    void goldStartsAtTheThreshold() {
        assertThat(rules.level(499)).isEqualTo(MemberLevel.GREEN);
        assertThat(rules.level(500)).isEqualTo(MemberLevel.GOLD);
        assertThat(rules.beansToGold(320)).isEqualTo(180);
        assertThat(rules.beansToGold(800)).isZero();
    }

    @Test
    void anEventBoostMultipliesWithTheLevel() {
        assertThat(rules.beansFor(new BigDecimal("33.90"), MemberLevel.GREEN, 200)).isEqualTo(66);
        assertThat(rules.beansFor(new BigDecimal("33.90"), MemberLevel.GOLD, 200)).isEqualTo(79); // 33 x 1.2 x 2 = 79.2
        assertThat(rules.beansFor(new BigDecimal("33.90"), MemberLevel.GOLD, 100))
                .isEqualTo(rules.beansFor(new BigDecimal("33.90"), MemberLevel.GOLD));
    }
}
