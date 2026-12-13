package com.atlas.menu.service;

import com.atlas.common.dto.OrderItemRequest;
import com.atlas.common.dto.PricedItem;
import com.atlas.common.dto.PricedOption;
import com.atlas.common.exception.BizException;
import com.atlas.common.result.ResultCode;
import com.atlas.menu.InMemoryCacheConfig;
import com.atlas.menu.vo.DrinkVO;
import com.atlas.menu.vo.MenuVO;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Prices always come from service-menu (BR-04): unit price = base price + surcharges of the chosen options,
 * and only options the item offers are accepted (BR-02). Uses the seed menu (data.sql).
 */
@SpringBootTest(properties = {InMemoryCacheConfig.NO_NACOS_1, InMemoryCacheConfig.NO_NACOS_2})
@Import(InMemoryCacheConfig.class)
class MenuPricingTest {

    private static final long LATTE = 1L;
    private static final long CAPPUCCINO = 4L;
    private static final long CARAMEL_MACCHIATO = 8L;
    private static final long CROISSANT = 22L;
    private static final long SANDWICH = 24L;
    private static final long BROWN_SUGAR_OAT_LATTE = 34L;
    private static final long BABYCCINO = 49L;

    @Autowired
    private MenuService menuService;

    @Test
    void defaultsApplyWhenNothingIsChosen() {
        PricedItem latte = price(LATTE, 1, null);

        assertThat(latte.getUnitPrice()).isEqualByComparingTo("28.00");
        assertThat(latte.getOptions()).extracting(PricedOption::getGroup)
                .containsExactly("SIZE", "TEMP", "SUGAR", "MILK", "SHOT", "SYRUP");
        assertThat(latte.getOptions()).extracting(PricedOption::getCode)
                .containsExactly("M", "ICED", "NONE", "WHOLE", "STANDARD", "NO_SYRUP");
        assertThat(latte.getName().getZh()).isEqualTo("拿铁");
        // service-promo matches combos by category, so every priced line carries it.
        assertThat(latte.getCategory()).isEqualTo("COFFEE");
    }

    @Test
    void surchargesAddUp() {
        // Large +4, oat milk +3, extra shot +5 on a 28.00 Latte; codes are case-insensitive.
        PricedItem latte = price(LATTE, 2, Map.of("size", "l", "MILK", "OAT", "SHOT", "EXTRA", "TEMP", "HOT"));

        assertThat(latte.getUnitPrice()).isEqualByComparingTo("40.00");
        assertThat(latte.getLineTotal()).isEqualByComparingTo("80.00");
        assertThat(latte.getOptions()).extracting(PricedOption::getCode)
                .containsExactly("L", "HOT", "NONE", "OAT", "EXTRA", "NO_SYRUP");
        assertThat(latte.getOptions()).extracting(PricedOption::getPriceDelta)
                .usingElementComparator(BigDecimal::compareTo)
                .containsExactly(new BigDecimal("4"), BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("3"), new BigDecimal("5"),
                        BigDecimal.ZERO);
    }

    @Test
    void extraLargeFlavourAndToppingAddUpToo() {
        // Extra large +7, almond milk +3, vanilla +3, decaf +2 on a 28.00 Latte.
        PricedItem latte = price(LATTE, 1, Map.of("SIZE", "XL", "MILK", "ALMOND", "SYRUP", "VANILLA", "SHOT", "DECAF"));
        assertThat(latte.getUnitPrice()).isEqualByComparingTo("43.00");

        // Cheese foam +5 on a 31.00 Brown Sugar Oat Latte; its recipe has no milk choice.
        PricedItem brownSugar = price(BROWN_SUGAR_OAT_LATTE, 2, Map.of("TOPPING", "CHEESE_FOAM"));
        assertThat(brownSugar.getUnitPrice()).isEqualByComparingTo("36.00");
        assertThat(brownSugar.getLineTotal()).isEqualByComparingTo("72.00");
        assertRejected(BROWN_SUGAR_OAT_LATTE, Map.of("MILK", "OAT"), ResultCode.OPTION_INVALID, "has no milk option");

        // Warming is free; the sandwich is warmed unless the customer says otherwise.
        PricedItem sandwich = price(SANDWICH, 1, null);
        assertThat(sandwich.getUnitPrice()).isEqualByComparingTo("22.00");
        assertThat(sandwich.getOptions()).extracting(PricedOption::getCode).containsExactly("WARM");
    }

    @Test
    void valuesTheItemDoesNotOfferAreRejected() {
        assertRejected(CAPPUCCINO, Map.of("TEMP", "ICED"), ResultCode.OPTION_INVALID, "Iced is not available for Cappuccino");
        assertRejected(LATTE, Map.of("SIZE", "XXL"), ResultCode.OPTION_INVALID, "Unknown size option XXL");
        assertRejected(CAPPUCCINO, Map.of("SIZE", "XL"), ResultCode.OPTION_INVALID, "Extra large is not available for Cappuccino");
    }

    @Test
    void groupsTheItemDoesNotOfferAreRejected() {
        assertRejected(CROISSANT, Map.of("SIZE", "L"), ResultCode.OPTION_INVALID, "Butter Croissant has no size option");
        assertRejected(LATTE, Map.of("TOPPING", "CREAM"), ResultCode.OPTION_INVALID, "Latte has no topping option");
        assertRejected(LATTE, Map.of("GLITTER", "GOLD"), ResultCode.OPTION_INVALID, "Latte has no option GLITTER");
    }

    @Test
    void itemsOffSaleAreRejected() {
        assertRejected(CARAMEL_MACCHIATO, null, ResultCode.DRINK_NOT_AVAILABLE, "not on sale");
    }

    @Test
    void bakeryHasNoOptions() {
        PricedItem croissant = price(CROISSANT, 3, null);

        assertThat(croissant.getOptions()).isEmpty();
        assertThat(croissant.getLineTotal()).isEqualByComparingTo("45.00");
        assertThat(croissant.getCategory()).isEqualTo("BAKERY");
    }

    @Test
    void kidsDrinksAreSmallAndCaffeineFree() {
        PricedItem babyccino = price(BABYCCINO, 1, null);

        assertThat(babyccino.getCategory()).isEqualTo("KIDS");
        assertThat(babyccino.getUnitPrice()).isEqualByComparingTo("8.00");
        assertThat(babyccino.getOptions()).extracting(PricedOption::getCode).containsExactly("WHOLE", "COCOA");
        // No espresso on a kids' drink.
        assertRejected(BABYCCINO, Map.of("SHOT", "EXTRA"), ResultCode.OPTION_INVALID, "has no espresso option");
    }

    @Test
    void menuListsEveryItemWithItsOptionsInBothLanguages() {
        MenuVO menu = menuService.getMenu();

        // The service's full menu (what is cached); the season filter is applied after it, see SeasonalMenuTest.
        assertThat(menu.getCategories()).hasSize(8);
        assertThat(menu.getDrinks()).hasSize(52);
        assertThat(menu.getOptionGroups()).hasSize(8);
        DrinkVO latte = menu.getDrinks().stream().filter(d -> d.getId() == LATTE).findFirst().orElseThrow();
        assertThat(latte.getName().getEn()).isEqualTo("Latte");
        assertThat(latte.getOptions()).hasSize(6);
        assertThat(latte.getTags()).containsExactly("BEST_SELLER");
        DrinkVO cappuccino = menuService.getDrink(CAPPUCCINO);
        assertThat(cappuccino.getOptions().get(1).getValues()).containsExactly("HOT");
    }

    private PricedItem price(long drinkId, int quantity, Map<String, String> options) {
        return menuService.priceItems(List.of(line(drinkId, quantity, options))).get(0);
    }

    private void assertRejected(long drinkId, Map<String, String> options, ResultCode code, String message) {
        assertThatThrownBy(() -> price(drinkId, 1, options))
                .isInstanceOf(BizException.class)
                .hasMessageContaining(message)
                .extracting("code").isEqualTo(code.getCode());
    }

    private static OrderItemRequest line(long drinkId, int quantity, Map<String, String> options) {
        OrderItemRequest item = new OrderItemRequest();
        item.setDrinkId(drinkId);
        item.setQuantity(quantity);
        item.setOptions(options);
        return item;
    }
}
