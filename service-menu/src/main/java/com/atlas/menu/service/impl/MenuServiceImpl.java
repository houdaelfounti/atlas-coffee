package com.atlas.menu.service.impl;

import com.atlas.common.exception.BizException;
import com.atlas.common.result.ResultCode;
import com.atlas.common.dto.OrderItemRequest;
import com.atlas.common.dto.PricedItem;
import com.atlas.menu.entity.Drink;
import com.atlas.menu.mapper.DrinkMapper;
import com.atlas.menu.service.MenuService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Reads of the menu are cached in Redis (cache "menu", keys menu::drinks and menu::<id>, TTL 10 min).
 * The "cache miss" log lines are the demo evidence: they only appear when the database is really queried.
 * Any stock change clears the whole cache so customers never see stale stock for long.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MenuServiceImpl implements MenuService {

    private final DrinkMapper drinkMapper;

    @Override
    @Cacheable(value = "menu", key = "'drinks'")
    public List<Drink> listAll() {
        log.info("Cache miss: loading the drink list from the database (cached as menu::drinks)");
        return drinkMapper.selectList(new LambdaQueryWrapper<Drink>()
                .orderByAsc(Drink::getCategory)
                .orderByAsc(Drink::getName));
    }

    @Override
    @Cacheable(value = "menu", key = "#id")
    public Drink getById(Long id) {
        log.info("Cache miss: loading drink {} from the database (cached as menu::{})", id, id);
        Drink drink = drinkMapper.selectById(id);
        if (drink == null) {
            throw new BizException(ResultCode.NOT_FOUND, "Drink not found");
        }
        return drink;
    }

    @Override
    public List<PricedItem> priceItems(List<OrderItemRequest> items) {
        List<PricedItem> result = new ArrayList<>();
        for (OrderItemRequest item : items) {
            requirePositiveQuantity(item);
            Drink drink = drinkMapper.selectById(item.getDrinkId());
            if (drink == null) {
                throw new BizException(ResultCode.DRINK_NOT_AVAILABLE, "Drink " + item.getDrinkId() + " does not exist");
            }
            if (!Boolean.TRUE.equals(drink.getOnSale())) {
                throw new BizException(ResultCode.DRINK_NOT_AVAILABLE, drink.getName() + " is not on sale");
            }
            if (!drink.getSize().equalsIgnoreCase(item.getSize())) {
                throw new BizException(ResultCode.DRINK_NOT_AVAILABLE,
                        drink.getName() + " is not available in size " + item.getSize());
            }
            BigDecimal lineTotal = drink.getPrice().multiply(BigDecimal.valueOf(item.getQuantity()));
            result.add(new PricedItem(drink.getId(), drink.getName(), drink.getSize(),
                    drink.getPrice(), item.getQuantity(), lineTotal));
        }
        return result;
    }

    @Override
    @Transactional
    @CacheEvict(value = "menu", allEntries = true)
    public boolean deductStock(List<OrderItemRequest> items) {
        for (OrderItemRequest item : items) {
            requirePositiveQuantity(item);
            int updated = drinkMapper.update(null, new LambdaUpdateWrapper<Drink>()
                    .eq(Drink::getId, item.getDrinkId())
                    .ge(Drink::getStock, item.getQuantity())
                    .setSql("stock = stock - " + item.getQuantity()));
            if (updated == 0) {
                throw new BizException(ResultCode.OUT_OF_STOCK);
            }
        }
        log.info("Stock deducted for {} line(s); menu cache cleared", items.size());
        return true;
    }

    @Override
    @Transactional
    @CacheEvict(value = "menu", allEntries = true)
    public boolean restoreStock(List<OrderItemRequest> items) {
        for (OrderItemRequest item : items) {
            requirePositiveQuantity(item);
            drinkMapper.update(null, new LambdaUpdateWrapper<Drink>()
                    .eq(Drink::getId, item.getDrinkId())
                    .setSql("stock = stock + " + item.getQuantity()));
        }
        log.info("Stock restored for {} line(s); menu cache cleared", items.size());
        return true;
    }

    /**
     * Second line of defence behind controller validation: a zero or negative quantity must never
     * reach a stock UPDATE (deducting -5 would add 5 cups, restoring -5 would remove 5).
     */
    private static void requirePositiveQuantity(OrderItemRequest item) {
        if (item.getQuantity() == null || item.getQuantity() <= 0) {
            throw new BizException(ResultCode.BAD_REQUEST, "Quantity must be positive");
        }
    }
}
