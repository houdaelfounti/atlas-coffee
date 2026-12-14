package com.atlas.menu.service;

import com.atlas.common.dto.OrderItemRequest;
import com.atlas.common.exception.BizException;
import com.atlas.common.result.ResultCode;
import com.atlas.menu.InMemoryCacheConfig;
import com.atlas.menu.entity.Drink;
import com.atlas.menu.mapper.DrinkMapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Stock is changed by one conditional UPDATE ({@code stock = stock - n WHERE stock >= n}), never
 * read-modify-write. These tests fire many deductions at the same instant and check that the store
 * never sells more cups than it has (AC-9 at the service level, BR-02).
 * <p>
 * Runs without Nacos or Redis: discovery is off and an in-memory cache replaces the Redis one.
 */
@SpringBootTest(properties = {InMemoryCacheConfig.NO_NACOS_1, InMemoryCacheConfig.NO_NACOS_2})
@Import(InMemoryCacheConfig.class)
class StockConcurrencyTest {

    private static final long LATTE = 1L;
    private static final long AMERICANO = 3L;

    @Autowired
    private MenuService menuService;

    @Autowired
    private DrinkMapper drinkMapper;

    @BeforeEach
    void resetLatteStock() {
        setStock(3);
    }

    @Test
    void twentyBuyersForThreeCupsSellExactlyThree() throws Exception {
        List<Boolean> results = buyInParallel(20, 1);

        assertThat(results).filteredOn(Boolean::booleanValue).hasSize(3);
        assertThat(stock()).isZero();
    }

    @Test
    void multiCupOrdersNeverOversell() throws Exception {
        setStock(10);

        List<Boolean> results = buyInParallel(10, 3);

        // 3 orders of 3 cups fit into 10; the 1 cup left is not enough for a fourth order.
        assertThat(results).filteredOn(Boolean::booleanValue).hasSize(3);
        assertThat(stock()).isEqualTo(1);
    }

    @Test
    void restoreGivesCupsBack() {
        menuService.deductStock(List.of(item(2)));
        assertThat(stock()).isEqualTo(1);

        menuService.restoreStock(List.of(item(2)));
        assertThat(stock()).isEqualTo(3);
    }

    @Test
    void optionsShareOneStock() {
        // A Large and a Medium Latte are two Lattes: 2 + 2 does not fit into 3, and nothing is deducted.
        assertThatThrownBy(() -> menuService.deductStock(List.of(item(2, Map.of("SIZE", "L")), item(2, Map.of("SIZE", "M")))))
                .isInstanceOf(BizException.class)
                .extracting("code").isEqualTo(ResultCode.OUT_OF_STOCK.getCode());
        assertThat(stock()).isEqualTo(3);

        menuService.deductStock(List.of(item(2, Map.of("SIZE", "L")), item(1, Map.of("SIZE", "M"))));
        assertThat(stock()).isZero();
    }

    @Test
    void oneMissingItemCancelsTheWholeDeduction() {
        int americanoBefore = stock(AMERICANO);

        // The Americano is deducted first (lower id), then the Latte fails: the transaction undoes both.
        assertThatThrownBy(() -> menuService.deductStock(List.of(item(5, null), americano(1))))
                .isInstanceOf(BizException.class);

        assertThat(stock()).isEqualTo(3);
        assertThat(stock(AMERICANO)).isEqualTo(americanoBefore);
    }

    @Test
    void nonPositiveQuantitiesNeverTouchStock() {
        // Deducting -5 would add 5 cups and restoring -5 would remove 5, so both are refused.
        assertThatThrownBy(() -> menuService.deductStock(List.of(item(-5))))
                .isInstanceOf(BizException.class)
                .extracting("code").isEqualTo(ResultCode.BAD_REQUEST.getCode());
        assertThatThrownBy(() -> menuService.restoreStock(List.of(item(0))))
                .isInstanceOf(BizException.class);

        assertThat(stock()).isEqualTo(3);
    }

    /** Starts all buyers at the same moment; true = stock deducted, false = sold out. */
    private List<Boolean> buyInParallel(int buyers, int cupsEach) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(buyers);
        CountDownLatch startSignal = new CountDownLatch(1);
        try {
            List<Future<Boolean>> futures = new ArrayList<>();
            for (int i = 0; i < buyers; i++) {
                futures.add(pool.submit(() -> {
                    startSignal.await();
                    try {
                        return menuService.deductStock(List.of(item(cupsEach)));
                    } catch (BizException e) {
                        assertThat(e.getCode()).isEqualTo(ResultCode.OUT_OF_STOCK.getCode());
                        return false;
                    }
                }));
            }
            startSignal.countDown();

            List<Boolean> results = new ArrayList<>();
            for (Future<Boolean> f : futures) {
                results.add(f.get(10, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    private static OrderItemRequest item(int quantity) {
        return item(quantity, null);
    }

    private static OrderItemRequest item(int quantity, Map<String, String> options) {
        OrderItemRequest item = new OrderItemRequest();
        item.setDrinkId(LATTE);
        item.setQuantity(quantity);
        item.setOptions(options);
        return item;
    }

    private static OrderItemRequest americano(int quantity) {
        OrderItemRequest item = item(quantity);
        item.setDrinkId(AMERICANO);
        return item;
    }

    private int stock() {
        return stock(LATTE);
    }

    private int stock(long drinkId) {
        return drinkMapper.selectById(drinkId).getStock();
    }

    private void setStock(int cups) {
        drinkMapper.update(null, new LambdaUpdateWrapper<Drink>()
                .eq(Drink::getId, LATTE)
                .set(Drink::getStock, cups));
    }
}
