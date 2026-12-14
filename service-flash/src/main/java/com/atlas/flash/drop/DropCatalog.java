package com.atlas.flash.drop;

import com.atlas.common.dto.LocalizedText;
import com.atlas.common.exception.BizException;
import com.atlas.common.result.ResultCode;
import com.atlas.flash.config.FlashProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.cloud.context.scope.refresh.RefreshScopeRefreshedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The drops from atlas.flash.drops, read fresh on every call so a Nacos change applies at once. A drop with
 * a mistake (no drink, no price, no cups, a bad time) is logged once and left out; the others keep working.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DropCatalog {

    private static final Pattern KEY = Pattern.compile("[a-z0-9-]{1,30}");
    private static final int MINUTES_PER_DAY = 24 * 60;

    private final FlashProperties properties;
    private final Set<String> reported = new HashSet<>();
    private String described;

    public List<Drop> drops() {
        List<Drop> result = new ArrayList<>();
        for (Map.Entry<String, FlashProperties.Drop> e : properties.getDrops().entrySet()) {
            FlashProperties.Drop d = e.getValue();
            if (d != null && d.isEnabled()) {
                Drop drop = check(e.getKey(), d);
                if (drop != null) {
                    result.add(drop);
                }
            }
        }
        result.sort(Comparator.comparingInt(Drop::sort).thenComparing(Drop::key));
        return result;
    }

    /** An enabled drop, or 404 (a switched-off drop looks like a missing one). */
    public Drop require(String key) {
        return drops().stream().filter(d -> d.key().equals(key)).findFirst()
                .orElseThrow(() -> new BizException(ResultCode.NOT_FOUND, "Flash drop not found"));
    }

    private Drop check(String key, FlashProperties.Drop d) {
        String problem = null;
        LocalTime at = null;
        if (!KEY.matcher(key).matches()) {
            problem = "its key must be lower-case letters, digits or '-'";
        } else if (isBlank(d.getNameEn())) {
            problem = "it needs name-en";
        } else if (d.getDrinkId() == null || d.getDrinkId() <= 0) {
            problem = "it needs drink-id";
        } else if (d.getPrice() == null || d.getPrice().signum() <= 0) {
            problem = "it needs a price above 0";
        } else if (d.getCups() <= 0) {
            problem = "it needs cups above 0";
        } else {
            try {
                at = LocalTime.parse(d.getDailyAt() == null ? "" : d.getDailyAt().trim());
            } catch (DateTimeParseException ex) {
                problem = "daily-at must be a time like 15:00";
            }
            if (at != null && (d.getMinutes() <= 0 || at.getHour() * 60 + at.getMinute() + d.getMinutes() > MINUTES_PER_DAY)) {
                problem = "minutes must be above 0 and end the drop before midnight";
            }
        }
        if (problem != null) {
            warnOnce(key, "Flash drop " + key + " ignored: " + problem);
            return null;
        }
        Map<String, String> options = new LinkedHashMap<>();
        if (d.getOptions() != null) {
            d.getOptions().forEach((group, value) -> {
                if (group != null && value != null && !value.isBlank()) {
                    options.put(group.trim().toUpperCase(Locale.ROOT), value.trim().toUpperCase(Locale.ROOT));
                }
            });
        }
        return new Drop(key, d.getSort(), text(d.getNameEn(), d.getNameZh()), text(d.getTaglineEn(), d.getTaglineZh()),
                d.getDrinkId(), Map.copyOf(options), d.getPrice().setScale(2, RoundingMode.HALF_UP), d.getCups(),
                at, d.getMinutes());
    }

    @EventListener(ApplicationReadyEvent.class)
    public void logAtStartup() {
        described = describe();
        log.info("Flash drops: {}", described);
    }

    @EventListener(RefreshScopeRefreshedEvent.class)
    public synchronized void onConfigRefresh() {
        reported.clear();
        String now = describe();
        if (!now.equals(described)) {
            log.info("Flash drops changed from Nacos Config: {} -> {}", described, now);
            described = now;
        }
    }

    private String describe() {
        List<String> parts = drops().stream()
                .map(d -> String.format("%s (drink %d at %s, %d cups, daily %s for %d min)",
                        d.key(), d.drinkId(), plain(d.price()), d.cups(), d.dailyAt(), d.minutes()))
                .toList();
        return parts.isEmpty() ? "none" : String.join(", ", parts);
    }

    private synchronized void warnOnce(String key, String message) {
        if (reported.add(key)) {
            log.error(message);
        }
    }

    private static String plain(BigDecimal value) {
        return value.toPlainString();
    }

    private static LocalizedText text(String en, String zh) {
        String english = en == null ? "" : en.trim();
        return new LocalizedText(english, isBlank(zh) ? english : zh.trim());
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
