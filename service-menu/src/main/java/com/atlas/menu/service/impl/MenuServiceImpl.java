package com.atlas.menu.service.impl;

import com.atlas.common.dto.LocalizedText;
import com.atlas.common.dto.OrderItemRequest;
import com.atlas.common.dto.PricedItem;
import com.atlas.common.dto.PricedOption;
import com.atlas.common.exception.BizException;
import com.atlas.common.result.ResultCode;
import com.atlas.menu.entity.Category;
import com.atlas.menu.entity.Drink;
import com.atlas.menu.entity.DrinkOption;
import com.atlas.menu.entity.OptionGroup;
import com.atlas.menu.entity.OptionValue;
import com.atlas.menu.mapper.CategoryMapper;
import com.atlas.menu.mapper.DrinkMapper;
import com.atlas.menu.mapper.DrinkOptionMapper;
import com.atlas.menu.mapper.OptionGroupMapper;
import com.atlas.menu.mapper.OptionValueMapper;
import com.atlas.menu.service.MenuService;
import com.atlas.menu.service.SeasonGate;
import com.atlas.menu.vo.CategoryVO;
import com.atlas.menu.vo.DrinkOptionVO;
import com.atlas.menu.vo.DrinkVO;
import com.atlas.menu.vo.MenuVO;
import com.atlas.menu.vo.OptionGroupVO;
import com.atlas.menu.vo.OptionValueVO;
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
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Reads of the menu are cached in Redis (cache "menu", keys menu::drinks and menu::<id>, TTL 10 min).
 * The "cache miss" log lines are the demo evidence: they only appear when the database is really queried.
 * Any stock change clears the whole cache so customers never see stale stock for long.
 * <p>
 * Lists put into cached objects are ArrayLists on purpose (see {@link MenuVO}).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MenuServiceImpl implements MenuService {

    private final DrinkMapper drinkMapper;
    private final CategoryMapper categoryMapper;
    private final OptionGroupMapper optionGroupMapper;
    private final OptionValueMapper optionValueMapper;
    private final DrinkOptionMapper drinkOptionMapper;
    private final SeasonGate seasonGate;

    // ---------------------------------------------------------------- reads (cached)

    @Override
    @Cacheable(value = "menu", key = "'drinks'")
    public MenuVO getMenu() {
        log.info("Cache miss: loading the menu from the database (cached as menu::drinks)");
        OptionCatalog catalog = loadOptions();
        List<Category> categories = categoryMapper.selectList(new LambdaQueryWrapper<Category>()
                .orderByAsc(Category::getSortOrder));
        Map<String, Integer> categoryRank = new LinkedHashMap<>();
        categories.forEach(c -> categoryRank.put(c.getCode(), categoryRank.size()));

        Map<Long, List<DrinkOption>> offered = drinkOptionMapper.selectList(null).stream()
                .collect(Collectors.groupingBy(DrinkOption::getDrinkId));
        List<DrinkVO> drinks = drinkMapper.selectList(null).stream()
                .sorted(Comparator.<Drink>comparingInt(d -> categoryRank.getOrDefault(d.getCategory(), Integer.MAX_VALUE))
                        .thenComparing(Drink::getSortOrder)
                        .thenComparing(Drink::getId))
                .map(d -> toVO(d, offered.getOrDefault(d.getId(), List.of()), catalog))
                .collect(Collectors.toCollection(ArrayList::new));

        return new MenuVO(
                categories.stream()
                        .map(c -> new CategoryVO(c.getCode(), new LocalizedText(c.getNameEn(), c.getNameZh())))
                        .collect(Collectors.toCollection(ArrayList::new)),
                catalog.groups().stream()
                        .map(g -> new OptionGroupVO(g.getCode(), new LocalizedText(g.getNameEn(), g.getNameZh()),
                                catalog.valuesOf(g.getCode()).stream()
                                        .map(v -> new OptionValueVO(v.getCode(),
                                                new LocalizedText(v.getNameEn(), v.getNameZh()), v.getPriceDelta()))
                                        .collect(Collectors.toCollection(ArrayList::new))))
                        .collect(Collectors.toCollection(ArrayList::new)),
                drinks);
    }

    @Override
    @Cacheable(value = "menu", key = "#id")
    public DrinkVO getDrink(Long id) {
        log.info("Cache miss: loading drink {} from the database (cached as menu::{})", id, id);
        Drink drink = drinkMapper.selectById(id);
        if (drink == null) {
            throw new BizException(ResultCode.NOT_FOUND, "Drink not found");
        }
        return toVO(drink, drinkOptionMapper.selectList(new LambdaQueryWrapper<DrinkOption>()
                .eq(DrinkOption::getDrinkId, id)), loadOptions());
    }

    // ---------------------------------------------------------------- pricing

    @Override
    public List<PricedItem> priceItems(List<OrderItemRequest> items) {
        items.forEach(MenuServiceImpl::requirePositiveQuantity);
        Set<Long> ids = items.stream().map(OrderItemRequest::getDrinkId).collect(Collectors.toSet());
        Map<Long, Drink> drinks = drinkMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(Drink::getId, Function.identity()));
        Map<Long, List<DrinkOption>> offered = drinkOptionMapper.selectList(new LambdaQueryWrapper<DrinkOption>()
                        .in(DrinkOption::getDrinkId, ids)).stream()
                .collect(Collectors.groupingBy(DrinkOption::getDrinkId));
        OptionCatalog catalog = loadOptions();

        List<PricedItem> result = new ArrayList<>();
        for (OrderItemRequest item : items) {
            Drink drink = drinks.get(item.getDrinkId());
            if (drink == null) {
                throw new BizException(ResultCode.DRINK_NOT_AVAILABLE, "Drink " + item.getDrinkId() + " does not exist");
            }
            if (!Boolean.TRUE.equals(drink.getOnSale())) {
                throw new BizException(ResultCode.DRINK_NOT_AVAILABLE, drink.getNameEn() + " is not on sale");
            }
            if (!seasonGate.isOnSale(drink.getSeason())) {
                throw new BizException(ResultCode.DRINK_NOT_AVAILABLE, drink.getNameEn()
                        + " is a seasonal item and not on the menu today");
            }
            List<PricedOption> chosen = resolveOptions(drink, offered.getOrDefault(drink.getId(), List.of()),
                    item.getOptions(), catalog);
            BigDecimal unitPrice = chosen.stream()
                    .map(PricedOption::getPriceDelta)
                    .reduce(drink.getPrice(), BigDecimal::add);
            result.add(new PricedItem(drink.getId(), drink.getCategory(), new LocalizedText(drink.getNameEn(), drink.getNameZh()), chosen,
                    unitPrice, item.getQuantity(), unitPrice.multiply(BigDecimal.valueOf(item.getQuantity()))));
        }
        return result;
    }

    /**
     * Every group the drink offers gets a value: the requested one if it is allowed, else the default.
     * Asking for a group the drink does not offer, or a value it does not allow, is an error, not ignored:
     * the customer must never pay for, or receive, something other than what they chose.
     */
    private static List<PricedOption> resolveOptions(Drink drink, List<DrinkOption> offered,
                                                     Map<String, String> requested, OptionCatalog catalog) {
        Map<String, String> wanted = normalize(requested);
        Map<String, DrinkOption> byGroup = offered.stream()
                .collect(Collectors.toMap(DrinkOption::getGroupCode, Function.identity()));
        for (String group : wanted.keySet()) {
            if (!byGroup.containsKey(group)) {
                OptionGroup g = catalog.group(group);
                throw new BizException(ResultCode.OPTION_INVALID, drink.getNameEn() + " has no "
                        + (g == null ? "option " + group : g.getNameEn().toLowerCase(Locale.ROOT) + " option"));
            }
        }

        List<PricedOption> chosen = new ArrayList<>();
        for (OptionGroup group : catalog.groups()) {
            DrinkOption option = byGroup.get(group.getCode());
            if (option == null) {
                continue;
            }
            String code = wanted.getOrDefault(group.getCode(), option.getDefaultCode());
            OptionValue value = catalog.value(group.getCode(), code);
            if (value == null || !allowed(option).contains(code)) {
                throw new BizException(ResultCode.OPTION_INVALID, value == null
                        ? "Unknown " + group.getNameEn().toLowerCase(Locale.ROOT) + " option " + code
                        : value.getNameEn() + " is not available for " + drink.getNameEn());
            }
            chosen.add(new PricedOption(group.getCode(), code,
                    new LocalizedText(value.getNameEn(), value.getNameZh()), value.getPriceDelta()));
        }
        return chosen;
    }

    /** Upper-case, trimmed codes; a blank value means "no choice", so the default applies. */
    private static Map<String, String> normalize(Map<String, String> options) {
        Map<String, String> result = new LinkedHashMap<>();
        if (options != null) {
            options.forEach((group, value) -> {
                if (group != null && value != null && !value.isBlank()) {
                    result.put(group.trim().toUpperCase(Locale.ROOT), value.trim().toUpperCase(Locale.ROOT));
                }
            });
        }
        return result;
    }

    // ---------------------------------------------------------------- stock

    @Override
    @Transactional
    @CacheEvict(value = "menu", allEntries = true)
    public boolean deductStock(List<OrderItemRequest> items) {
        Map<Long, Integer> perDrink = quantitiesPerDrink(items);
        perDrink.forEach((drinkId, quantity) -> {
            int updated = drinkMapper.update(null, new LambdaUpdateWrapper<Drink>()
                    .eq(Drink::getId, drinkId)
                    .ge(Drink::getStock, quantity)
                    .setSql("stock = stock - " + quantity));
            if (updated == 0) {
                // Throwing rolls back the items already deducted in this call: all or nothing.
                Drink drink = drinkMapper.selectById(drinkId);
                throw new BizException(ResultCode.OUT_OF_STOCK,
                        drink == null ? ResultCode.OUT_OF_STOCK.getMessage() : drink.getNameEn() + " is sold out");
            }
        });
        log.info("Stock deducted for {}; menu cache cleared", describe(perDrink));
        return true;
    }

    @Override
    @Transactional
    @CacheEvict(value = "menu", allEntries = true)
    public boolean restoreStock(List<OrderItemRequest> items) {
        Map<Long, Integer> perDrink = quantitiesPerDrink(items);
        perDrink.forEach((drinkId, quantity) -> drinkMapper.update(null, new LambdaUpdateWrapper<Drink>()
                .eq(Drink::getId, drinkId)
                .setSql("stock = stock + " + quantity)));
        log.info("Stock restored for {}; menu cache cleared", describe(perDrink));
        return true;
    }

    /**
     * Stock is per item, whatever the options: a Large Oat Latte and a Medium Latte are two Lattes.
     * Sorted by id, so concurrent orders lock rows in the same order and cannot deadlock each other.
     */
    private static Map<Long, Integer> quantitiesPerDrink(List<OrderItemRequest> items) {
        Map<Long, Integer> perDrink = new TreeMap<>();
        for (OrderItemRequest item : items) {
            requirePositiveQuantity(item);
            perDrink.merge(item.getDrinkId(), item.getQuantity(), Integer::sum);
        }
        return perDrink;
    }

    private static String describe(Map<Long, Integer> perDrink) {
        return perDrink.entrySet().stream()
                .map(e -> "drink " + e.getKey() + " x" + e.getValue())
                .collect(Collectors.joining(", "));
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

    // ---------------------------------------------------------------- mapping

    private static DrinkVO toVO(Drink d, List<DrinkOption> offered, OptionCatalog catalog) {
        Map<String, DrinkOption> byGroup = offered.stream()
                .collect(Collectors.toMap(DrinkOption::getGroupCode, Function.identity()));
        List<DrinkOptionVO> options = new ArrayList<>();
        for (OptionGroup group : catalog.groups()) {
            DrinkOption option = byGroup.get(group.getCode());
            if (option != null) {
                Set<String> allowed = allowed(option);
                options.add(new DrinkOptionVO(group.getCode(),
                        catalog.valuesOf(group.getCode()).stream()
                                .map(OptionValue::getCode)
                                .filter(allowed::contains)
                                .collect(Collectors.toCollection(ArrayList::new)),
                        option.getDefaultCode()));
            }
        }
        return new DrinkVO(d.getId(), d.getCategory(),
                new LocalizedText(d.getNameEn(), d.getNameZh()),
                new LocalizedText(d.getDescEn(), d.getDescZh()),
                d.getImage(), splitCodes(d.getTags()), d.getPrice(), d.getStock(), d.getOnSale(), options,
                d.getSeason());
    }

    private static Set<String> allowed(DrinkOption option) {
        return Set.copyOf(splitCodes(option.getValueCodes()));
    }

    private static ArrayList<String> splitCodes(String csv) {
        if (csv == null || csv.isBlank()) {
            return new ArrayList<>();
        }
        return Arrays.stream(csv.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toCollection(ArrayList::new));
    }

    /** All option groups and values (a few rows), ordered for display. */
    private OptionCatalog loadOptions() {
        List<OptionGroup> groups = optionGroupMapper.selectList(new LambdaQueryWrapper<OptionGroup>()
                .orderByAsc(OptionGroup::getSortOrder));
        Map<String, Map<String, OptionValue>> values = new LinkedHashMap<>();
        optionValueMapper.selectList(new LambdaQueryWrapper<OptionValue>()
                        .orderByAsc(OptionValue::getGroupCode)
                        .orderByAsc(OptionValue::getSortOrder))
                .forEach(v -> values.computeIfAbsent(v.getGroupCode(), k -> new LinkedHashMap<>()).put(v.getCode(), v));
        return new OptionCatalog(groups, values);
    }

    private record OptionCatalog(List<OptionGroup> groups, Map<String, Map<String, OptionValue>> values) {

        OptionGroup group(String code) {
            return groups.stream().filter(g -> g.getCode().equals(code)).findFirst().orElse(null);
        }

        OptionValue value(String group, String code) {
            return values.getOrDefault(group, Map.of()).get(code);
        }

        List<OptionValue> valuesOf(String group) {
            return List.copyOf(values.getOrDefault(group, Map.of()).values());
        }
    }
}
