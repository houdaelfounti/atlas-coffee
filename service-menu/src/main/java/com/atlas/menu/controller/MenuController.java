package com.atlas.menu.controller;

import com.atlas.common.dto.CatalogItemDTO;
import com.atlas.common.dto.LocalizedText;
import com.atlas.common.dto.OrderItemRequest;
import com.atlas.common.dto.PricedItem;
import com.atlas.common.result.Result;
import com.atlas.menu.service.MenuService;
import com.atlas.menu.service.SeasonGate;
import com.atlas.menu.vo.CategoryVO;
import com.atlas.menu.vo.DrinkOptionVO;
import com.atlas.menu.vo.DrinkVO;
import com.atlas.menu.vo.MenuVO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * {@code @Validated} turns on method-level validation, which is what makes
 * {@code List<@Valid OrderItemRequest>} check every element. A plain {@code @Valid} on a
 * List validates nothing inside it. Violations surface as ConstraintViolationException (400).
 */
@Validated
@RestController
@RequestMapping("/menu")
@RequiredArgsConstructor
public class MenuController {

    private final MenuService menuService;
    private final SeasonGate seasonGate;

    /**
     * The whole menu: categories, option groups with their surcharges, and every item on the menu today
     * (cached; seasonal items appear only while their season runs, see {@link SeasonGate}).
     */
    @GetMapping("/drinks")
    public Result<MenuVO> menu() {
        return Result.ok(seasonGate.visible(menuService.getMenu()));
    }

    /**
     * Internal (the gateway has no route for it): the cached menu as one flat list in the shared
     * {@link CatalogItemDTO} contract, for other services such as service-assistant.
     */
    @GetMapping("/catalog")
    public Result<List<CatalogItemDTO>> catalog() {
        MenuVO menu = seasonGate.visible(menuService.getMenu());
        Map<String, LocalizedText> categoryNames = menu.getCategories().stream()
                .collect(Collectors.toMap(CategoryVO::getCode, CategoryVO::getName));
        return Result.ok(menu.getDrinks().stream().map(d -> new CatalogItemDTO(
                d.getId(), d.getCategory(), categoryNames.get(d.getCategory()), d.getName(), d.getDescription(),
                d.getImage(), d.getTags(), d.getPrice(), d.getStock(), d.getOnSale(),
                d.getOptions().stream().collect(Collectors.toMap(DrinkOptionVO::getGroup, DrinkOptionVO::getValues,
                        (a, b) -> a, LinkedHashMap::new))
        )).toList());
    }

    @GetMapping("/drink/{id}")
    public Result<DrinkVO> getById(@PathVariable Long id) {
        return Result.ok(seasonGate.visible(menuService.getDrink(id)));
    }

    /** Validate items and options and return priced lines (used by service-order, internal). */
    @PostMapping("/prices")
    public Result<List<PricedItem>> priceItems(@RequestBody @NotEmpty List<@Valid OrderItemRequest> items) {
        return Result.ok(menuService.priceItems(items));
    }

    @PostMapping("/stock/deduct")
    public Result<Boolean> deductStock(@RequestBody @NotEmpty List<@Valid OrderItemRequest> items) {
        return Result.ok(menuService.deductStock(items));
    }

    @PostMapping("/stock/restore")
    public Result<Boolean> restoreStock(@RequestBody @NotEmpty List<@Valid OrderItemRequest> items) {
        return Result.ok(menuService.restoreStock(items));
    }
}
