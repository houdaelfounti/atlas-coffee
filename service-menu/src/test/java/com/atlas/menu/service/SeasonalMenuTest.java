package com.atlas.menu.service;

import com.atlas.common.dto.CatalogItemDTO;
import com.atlas.common.dto.OrderItemRequest;
import com.atlas.common.dto.PricedItem;
import com.atlas.common.exception.BizException;
import com.atlas.common.result.Result;
import com.atlas.common.result.ResultCode;
import com.atlas.menu.InMemoryCacheConfig;
import com.atlas.menu.client.PromoClient;
import com.atlas.menu.controller.MenuController;
import com.atlas.menu.vo.DrinkVO;
import com.atlas.menu.vo.MenuVO;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

/**
 * BR-18: seasonal items (season CHRISTMAS in data.sql) are on the menu and can be ordered only while
 * service-promo says their season runs; if service-promo is down they are hidden and the rest of the
 * menu works. cache-seconds=0 makes every call ask the (mocked) service-promo.
 */
@SpringBootTest(properties = {InMemoryCacheConfig.NO_NACOS_1, InMemoryCacheConfig.NO_NACOS_2,
        "atlas.menu.seasons.cache-seconds=0",
        // Its own in-memory database: the mocked PromoClient makes this a second Spring context, and the
        // seed script must not run twice on the one the other menu tests share.
        "spring.datasource.url=jdbc:h2:mem:atlas_menu_seasonal;MODE=MySQL;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"})
@Import(InMemoryCacheConfig.class)
class SeasonalMenuTest {

    private static final long GINGERBREAD_LATTE = 26L;
    private static final long AMERICANO = 3L;

    @Autowired
    private MenuController controller;
    @Autowired
    private MenuService menuService;
    @MockBean
    private PromoClient promoClient;

    @Test
    void outOfSeasonTheChristmasItemsAreHiddenAndRefused() {
        when(promoClient.seasons()).thenReturn(Result.ok(List.of()));

        MenuVO menu = controller.menu().getData();

        assertThat(menu.getDrinks()).hasSize(44).noneMatch(d -> d.getSeason() != null);
        assertThat(menu.getCategories()).hasSize(6).noneMatch(c -> c.getCode().equals("SEASONAL")); // no empty tab
        assertThat(controller.catalog().getData()).extracting(CatalogItemDTO::getId).doesNotContain(GINGERBREAD_LATTE);
        // A saved link still opens the item, marked not on sale; the cached copy stays as it was.
        assertThat(controller.getById(GINGERBREAD_LATTE).getData().getOnSale()).isFalse();
        assertThat(menuService.getDrink(GINGERBREAD_LATTE).getOnSale()).isTrue();
        assertThatThrownBy(() -> price(GINGERBREAD_LATTE)).isInstanceOf(BizException.class)
                .extracting(e -> ((BizException) e).getCode()).isEqualTo(ResultCode.DRINK_NOT_AVAILABLE.getCode());
    }

    @Test
    void duringTheSeasonTheyAreOnTheMenuWithOptions() {
        when(promoClient.seasons()).thenReturn(Result.ok(List.of("CHRISTMAS")));

        MenuVO menu = controller.menu().getData();
        DrinkVO gingerbread = controller.getById(GINGERBREAD_LATTE).getData();

        assertThat(menu.getDrinks()).hasSize(48);
        assertThat(menu.getCategories()).hasSize(7);
        assertThat(menu.getDrinks().get(0).getCategory()).isEqualTo("SEASONAL"); // first category on the menu
        assertThat(gingerbread.getOnSale()).isTrue();
        assertThat(gingerbread.getName().getZh()).isEqualTo("姜饼拿铁");
        // 32 + Large 4 + Oat 3 = 39
        PricedItem priced = menuService.priceItems(List.of(item(GINGERBREAD_LATTE,
                Map.of("SIZE", "L", "MILK", "OAT")))).get(0);
        assertThat(priced.getUnitPrice()).isEqualByComparingTo("39.00");
    }

    @Test
    void whenServicePromoIsDownTheRegularMenuStillWorks() {
        when(promoClient.seasons()).thenThrow(new IllegalStateException("connection refused"));

        assertThat(controller.menu().getData().getDrinks()).hasSize(44);
        assertThat(price(AMERICANO).getUnitPrice()).isEqualByComparingTo("22.00");
        assertThatThrownBy(() -> price(GINGERBREAD_LATTE)).isInstanceOf(BizException.class);
    }

    private PricedItem price(long drinkId) {
        return menuService.priceItems(List.of(item(drinkId, Map.of()))).get(0);
    }

    private static OrderItemRequest item(long drinkId, Map<String, String> options) {
        OrderItemRequest item = new OrderItemRequest();
        item.setDrinkId(drinkId);
        item.setQuantity(1);
        item.setOptions(options);
        return item;
    }
}
