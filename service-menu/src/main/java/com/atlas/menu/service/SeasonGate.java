package com.atlas.menu.service;

import com.atlas.common.result.Result;
import com.atlas.common.result.ResultCode;
import com.atlas.menu.client.PromoClient;
import com.atlas.menu.config.SeasonProperties;
import com.atlas.menu.vo.CategoryVO;
import com.atlas.menu.vo.DrinkVO;
import com.atlas.menu.vo.MenuVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Seasonal items (BR-18): an item with a season, e.g. CHRISTMAS, is on sale only while service-promo runs
 * an event with that season. service-promo owns the calendar; service-menu asks it and reuses the answer
 * for cacheSeconds, so the menu does not call promo on every request.
 * <p>
 * Fails closed: if service-promo cannot be reached, seasonal items are hidden and cannot be ordered, and the
 * regular menu keeps working. The menu cache (Redis) always holds every item; the filter runs after it,
 * so a season starting or ending never needs a cache flush.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SeasonGate {

    private final PromoClient promoClient;
    private final SeasonProperties properties;

    private volatile Set<String> seasons = Set.of();
    private volatile long loadedAt;
    private volatile boolean loaded;
    private volatile boolean promoDown;

    /** True for regular items, and for seasonal items whose season is running. */
    public boolean isOnSale(String season) {
        return season == null || season.isBlank() || activeSeasons().contains(season);
    }

    public Set<String> activeSeasons() {
        if (!loaded || System.currentTimeMillis() - loadedAt >= properties.getCacheSeconds() * 1000L) {
            refresh();
        }
        return seasons;
    }

    /** The menu as customers see it: seasonal items out of season are left out. */
    public MenuVO visible(MenuVO menu) {
        List<DrinkVO> drinks = menu.getDrinks().stream()
                .filter(d -> isOnSale(d.getSeason()))
                .collect(Collectors.toCollection(ArrayList::new));
        if (drinks.size() == menu.getDrinks().size()) {
            return menu;
        }
        // A category left without items (Seasonal specials out of season) is dropped too.
        Set<String> used = drinks.stream().map(DrinkVO::getCategory).collect(Collectors.toSet());
        List<CategoryVO> categories = menu.getCategories().stream()
                .filter(c -> used.contains(c.getCode()))
                .collect(Collectors.toCollection(ArrayList::new));
        return new MenuVO(categories, menu.getOptionGroups(), drinks);
    }

    /** A single item, marked not on sale when out of season (a link to it still opens, but cannot be ordered). */
    public DrinkVO visible(DrinkVO drink) {
        return isOnSale(drink.getSeason()) ? drink : drink.offSale();
    }

    private synchronized void refresh() {
        if (loaded && System.currentTimeMillis() - loadedAt < properties.getCacheSeconds() * 1000L) {
            return; // another thread refreshed while this one waited
        }
        Set<String> now;
        try {
            Result<List<String>> answer = promoClient.seasons();
            if (answer == null || answer.getCode() != ResultCode.SUCCESS.getCode() || answer.getData() == null) {
                throw new IllegalStateException(answer == null ? "no answer" : answer.getMessage());
            }
            now = Set.copyOf(answer.getData());
            if (promoDown) {
                log.info("service-promo reachable again");
                promoDown = false;
            }
        } catch (RuntimeException e) {
            if (!promoDown) {
                log.warn("service-promo unavailable ({}): seasonal items hidden until it answers", e.getMessage());
                promoDown = true;
            }
            now = Set.of();
        }
        if (!now.equals(seasons)) {
            log.info("Seasonal menu: {} -> {}", seasons.isEmpty() ? "none" : seasons, now.isEmpty() ? "none" : now);
        }
        seasons = now;
        loadedAt = System.currentTimeMillis();
        loaded = true;
    }
}
