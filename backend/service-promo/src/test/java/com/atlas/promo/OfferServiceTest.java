package com.atlas.promo;

import com.atlas.common.dto.AppliedOfferDTO;
import com.atlas.common.dto.LocalizedText;
import com.atlas.common.dto.OfferHintDTO;
import com.atlas.common.dto.OfferLine;
import com.atlas.common.dto.OfferQuoteDTO;
import com.atlas.common.exception.BizException;
import com.atlas.common.result.ResultCode;
import com.atlas.promo.config.PromoProperties;
import com.atlas.promo.config.PromoProperties.Offer;
import com.atlas.promo.offer.OfferEngine;
import com.atlas.promo.offer.OfferRule;
import com.atlas.promo.offer.OfferRule.ItemSet;
import com.atlas.promo.offer.OfferRule.Kind;
import com.atlas.promo.offer.OfferRule.SlotRule;
import com.atlas.promo.offer.OfferService;
import com.atlas.promo.offer.vo.OfferVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Offers with the real configuration in application.yml (Study Session ¥6 off from 12:00, Family Table 15 %,
 * Little Ones a free Babyccino up to 3 times, Bring a Friend a ¥5 coupon for 2 drinks). Prices are the seed
 * menu's; the quote never trusts anything but the lines service-order sends.
 */
@SpringBootTest(properties = {
        "spring.cloud.nacos.discovery.enabled=false",
        "spring.cloud.service-registry.auto-registration.enabled=false",
        "spring.cloud.nacos.config.enabled=false",
})
class OfferServiceTest {

    @TestConfiguration
    static class Clocks {
        @Bean
        @Primary
        TestClock testClock() {
            return new TestClock();
        }
    }

    @Autowired
    private OfferService offers;
    @Autowired
    private PromoProperties properties;
    @Autowired
    private TestClock clock;
    @MockBean
    private com.atlas.promo.client.RewardsClient rewardsClient;

    @BeforeEach
    void afternoon() {
        clock.at("2026-12-16T15:00");
    }

    @Test
    void studySessionTakesSixOffACoffeeAndAPastry() {
        OfferQuoteDTO quote = offers.quote(List.of(americanoLarge(1), croissant(1)));

        assertThat(quote.getApplied()).extracting(AppliedOfferDTO::getCode).containsExactly("STUDY");
        assertThat(quote.getDiscount()).isEqualByComparingTo("6.00");
        // One drink: one more and a member gets the Bring a Friend coupon.
        assertThat(quote.getGift()).isNull();
        assertThat(quote.getHints()).extracting(OfferHintDTO::getOfferCode).containsExactly("PAIR");
        assertThat(quote.getHints().get(0).getAdd().getEn()).isEqualTo("a grown-up drink");
    }

    @Test
    void studySessionStartsAtNoonAndNacosCanMoveIt() {
        clock.at("2026-12-16T10:00");
        assertThat(offers.quote(List.of(americanoLarge(1), croissant(1))).getDiscount()).isEqualByComparingTo("0");
        OfferVO study = offers.list().get(0);
        assertThat(study.code()).isEqualTo("STUDY");
        assertThat(study.availableNow()).isFalse();
        assertThat(study.fromHour()).isEqualTo(12);

        // What a Nacos publish does: the next quote reads the new value.
        Offer config = properties.getOffers().get("study");
        try {
            config.setFromHour(9);
            config.setAmountOff(new BigDecimal("8.00"));
            assertThat(offers.quote(List.of(americanoLarge(1), croissant(1))).getDiscount()).isEqualByComparingTo("8.00");
        } finally {
            config.setFromHour(12);
            config.setAmountOff(new BigDecimal("6.00"));
        }
    }

    @Test
    void theBestCombinationWinsAndEachItemCountsOnce() {
        // The Latte can go with the croissant (Study, ¥6) or the Babyccino (Little Ones, ¥8 free): ¥8 wins.
        OfferQuoteDTO quote = offers.quote(List.of(latte(1), babyccino(1), croissant(1)));

        assertThat(quote.getApplied()).extracting(AppliedOfferDTO::getCode).containsExactly("LITTLE_ONES");
        assertThat(quote.getDiscount()).isEqualByComparingTo("8.00");
        // The croissant is left over: a coffee more completes Study Session.
        assertThat(quote.getHints()).extracting(OfferHintDTO::getOfferCode).contains("STUDY");
    }

    @Test
    void littleOnesGivesAtMostThreeBabyccinosAndFourDrinksEarnTheGift() {
        OfferQuoteDTO quote = offers.quote(List.of(
                new OfferLine(2L, "COFFEE", new BigDecimal("30.00"), 4), babyccino(4)));

        AppliedOfferDTO littleOnes = quote.getApplied().get(0);
        assertThat(littleOnes.getCode()).isEqualTo("LITTLE_ONES");
        assertThat(littleOnes.getTimes()).isEqualTo(3);
        assertThat(quote.getDiscount()).isEqualByComparingTo("24.00");
        assertThat(quote.getGift().getCouponCode()).isEqualTo("NEXT5");
        assertThat(quote.getGift().getDiscount()).isEqualByComparingTo("5.00");
        assertThat(quote.getGift().getMinSpend()).isEqualByComparingTo("25.00");
        assertThat(quote.getGift().getValidDays()).isEqualTo(7);
    }

    @Test
    void familyTableIsFifteenPercentOffTheWholeSet() {
        OfferQuoteDTO quote = offers.quote(List.of(
                new OfferLine(9L, "SIGNATURE", new BigDecimal("29.00"), 1),
                new OfferLine(7L, "TEA", new BigDecimal("33.00"), 1),       // Matcha Latte with oat milk
                new OfferLine(50L, "KIDS", new BigDecimal("12.00"), 1),
                croissant(1),
                new OfferLine(48L, "BAKERY", new BigDecimal("9.00"), 1)));

        // 29 + 33 + 12 + 15 + 9 = 98, 15 % = 14.70 (more than Study's ¥6 for the Coconut Latte and a pastry).
        assertThat(quote.getApplied()).extracting(AppliedOfferDTO::getCode).containsExactly("FAMILY");
        assertThat(quote.getDiscount()).isEqualByComparingTo("14.70");
        assertThat(quote.getGift().getCouponCode()).isEqualTo("NEXT5");
    }

    @Test
    void kidsDrinksAndPastriesDoNotCountTowardsTheGift() {
        OfferQuoteDTO quote = offers.quote(List.of(latte(1), new OfferLine(50L, "KIDS", new BigDecimal("12.00"), 1),
                croissant(2)));

        assertThat(quote.getGift()).isNull();
        assertThat(quote.getHints()).extracting(OfferHintDTO::getOfferCode).contains("PAIR");

        assertThat(offers.quote(List.of(latte(1), americanoLarge(1))).getGift().getCouponCode()).isEqualTo("NEXT5");
    }

    @Test
    void anOfferWithAMistakeIsLeftOutAndTheOthersKeepWorking() {
        Offer family = properties.getOffers().get("family");
        Offer study = properties.getOffers().get("study");
        try {
            family.getSlots().get(1).setGroup("toddlers");   // no such item group
            study.setEnabled(false);
            assertThat(offers.list()).extracting(OfferVO::code).containsExactly("LITTLE_ONES", "PAIR");
            assertThat(offers.quote(List.of(americanoLarge(1), croissant(1))).getApplied()).isEmpty();
        } finally {
            family.getSlots().get(1).setGroup("kids");
            study.setEnabled(true);
        }
        assertThat(offers.list()).hasSize(4);
    }

    @Test
    void benefitsAreWordedFromTheNumbersInBothLanguages() {
        List<OfferVO> list = offers.list();

        assertThat(list).extracting(o -> o.benefit().getEn())
                .containsExactly("¥6 off", "15% off", "a Babyccino on us", "¥5 off next visit");
        assertThat(list).extracting(o -> o.benefit().getZh())
                .containsExactly("立减¥6", "8.5折", "送一杯宝宝奇诺", "下次立减¥5");
        assertThat(list).extracting(OfferVO::membersOnly).containsExactly(false, false, false, true);
        assertThat(list.get(0).suggestion().get(0).options()).containsEntry("SIZE", "L");
    }

    @Test
    void aQuoteNeedsRealLines() {
        assertThatThrownBy(() -> offers.quote(List.of(new OfferLine(3L, "COFFEE", new BigDecimal("-1"), 1))))
                .isInstanceOf(BizException.class)
                .extracting("code").isEqualTo(ResultCode.BAD_REQUEST.getCode());
        assertThat(offers.quote(List.of()).getDiscount()).isEqualByComparingTo("0");
    }

    @Test
    void aSetNeverTakesOffMoreThanItCostsAndRoundsOnce() {
        ItemSet coffee = new ItemSet("coffee", new LocalizedText("a coffee", "一杯咖啡"), Set.of("COFFEE"), Set.of());
        ItemSet pastry = new ItemSet("pastry", new LocalizedText("a pastry", "一份烘焙"), Set.of("BAKERY"), Set.of());
        OfferRule huge = new OfferRule("huge", "HUGE", Kind.COMBO, 1, new LocalizedText("Huge", "大"), null, 0, 24,
                new BigDecimal("50.00"), 0, 1, List.of(new SlotRule(coffee, 1, 0), new SlotRule(pastry, 1, 0)), null, List.of());
        OfferRule third = new OfferRule("third", "THIRD", Kind.COMBO, 1, new LocalizedText("Third", "三"), null, 0, 24,
                BigDecimal.ZERO, 15, 1, List.of(new SlotRule(coffee, 1, 15)), null, List.of());

        assertThat(OfferEngine.quote(List.of(huge), List.of(americanoLarge(1), new OfferLine(48L, "BAKERY", new BigDecimal("9.00"), 1)))
                .getDiscount()).isEqualByComparingTo("35.00");   // 26 + 9, not 50
        // 15 % of 10.10 = 1.515, rounded half up once.
        assertThat(OfferEngine.quote(List.of(third), List.of(new OfferLine(1L, "COFFEE", new BigDecimal("10.10"), 1)))
                .getDiscount()).isEqualByComparingTo("1.52");
    }

    // ---------------------------------------------------------------- seed menu lines

    private static OfferLine latte(int n) {
        return new OfferLine(1L, "COFFEE", new BigDecimal("28.00"), n);
    }

    private static OfferLine americanoLarge(int n) {
        return new OfferLine(3L, "COFFEE", new BigDecimal("26.00"), n);
    }

    private static OfferLine babyccino(int n) {
        return new OfferLine(49L, "KIDS", new BigDecimal("8.00"), n);
    }

    private static OfferLine croissant(int n) {
        return new OfferLine(22L, "BAKERY", new BigDecimal("15.00"), n);
    }
}
