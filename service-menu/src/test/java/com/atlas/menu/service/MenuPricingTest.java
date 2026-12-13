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

    @Autowired
    private MenuService menuService;

    @Test
    void defaultsApplyWhenNothingIsChosen() {
        PricedItem latte = price(LATTE, 1, null);

        assertThat(latte.getUnitPrice()).isEqualByComparingTo("28.00");
        assertThat(latte.getOptions()).extracting(PricedOption::getGroup)
                .containsExactly("SIZE", "TEMP", "SUGAR", "MILK", "SHOT");
        assertThat(latte.getOptions()).extracting(PricedOption::getCode)
                .containsExactly("M", "ICED", "NONE", "WHOLE", "STANDARD");
        assertThat(latte.getName().getZh()).isEqualTo("拿铁");
    }

    @Test
    void surchargesAddUp() {
        // Large +4, oat milk +3, extra shot +5 on a 28.00 Latte; codes are case-insensitive.
        PricedItem latte = price(LATTE, 2, Map.of("size", "l", "MILK", "OAT", "SHOT", "EXTRA", "TEMP", "HOT"));

        assertThat(latte.getUnitPrice()).isEqualByComparingTo("40.00");
        assertThat(latte.getLineTotal()).isEqualByComparingTo("80.00");
        assertThat(latte.getOptions()).extracting(PricedOption::getCode)
                .containsExactly("L", "HOT", "NONE", "OAT", "EXTRA");
        assertThat(latte.getOptions()).extracting(PricedOption::getPriceDelta)
                .usingElementComparator(BigDecimal::compareTo)
                .containsExactly(new BigDecimal("4"), BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("3"), new BigDecimal("5"));
    }

    @Test
    void valuesTheItemDoesNotOfferAreRejected() {
        assertRejected(CAPPUCCINO, Map.of("TEMP", "ICED"), ResultCode.OPTION_INVALID, "Iced is not available for Cappuccino");
        assertRejected(LATTE, Map.of("SIZE", "XL"), ResultCode.OPTION_INVALID, "Unknown size option XL");
    }

    @Test
    void groupsTheItemDoesNotOfferAreRejected() {
        assertRejected(CROISSANT, Map.of("SIZE", "L"), ResultCode.OPTION_INVALID, "Butter Croissant has no size option");
        assertRejected(LATTE, Map.of("TOPPING", "CREAM"), ResultCode.OPTION_INVALID, "Latte has no option TOPPING");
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
    }

    @Test
    void menuListsEveryItemWithItsOptionsInBothLanguages() {
        MenuVO menu = menuService.getMenu();

        // The service's full menu (what is cached); the season filter is applied after it, see SeasonalMenuTest.
        assertThat(menu.getCategories()).hasSize(7);
        assertThat(menu.getDrinks()).hasSize(29);
        assertThat(menu.getOptionGroups()).hasSize(5);
        DrinkVO latte = menu.getDrinks().stream().filter(d -> d.getId() == LATTE).findFirst().orElseThrow();
        assertThat(latte.getName().getEn()).isEqualTo("Latte");
        assertThat(latte.getOptions()).hasSize(5);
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
