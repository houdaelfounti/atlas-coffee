package com.atlas.menu.controller;

import com.atlas.common.dto.OrderItemRequest;
import com.atlas.common.dto.PricedItem;
import com.atlas.common.result.Result;
import com.atlas.menu.service.MenuService;
import com.atlas.menu.vo.DrinkVO;
import com.atlas.menu.vo.MenuVO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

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

    /** The whole menu: categories, option groups with their surcharges, and every item (cached). */
    @GetMapping("/drinks")
    public Result<MenuVO> menu() {
        return Result.ok(menuService.getMenu());
    }

    @GetMapping("/drink/{id}")
    public Result<DrinkVO> getById(@PathVariable Long id) {
        return Result.ok(menuService.getDrink(id));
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
