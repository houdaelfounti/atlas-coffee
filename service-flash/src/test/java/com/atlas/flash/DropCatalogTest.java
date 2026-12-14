package com.atlas.flash;

import com.atlas.common.exception.BizException;
import com.atlas.common.result.ResultCode;
import com.atlas.flash.config.FlashProperties;
import com.atlas.flash.drop.Drop;
import com.atlas.flash.drop.DropCatalog;
import com.atlas.flash.drop.DropWindow;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Drops from configuration and the daily window of a run: pure rules, no Redis or Spring needed. */
class DropCatalogTest {

    private static final ZoneId SHANGHAI = ZoneId.of("Asia/Shanghai");

    @Test
    void aValidDropIsReadAndItsOptionsNormalised() {
        FlashProperties.Drop d = coconut();
        d.setOptions(new LinkedHashMap<>(Map.of("size", "l", "temp", " hot ")));
        Drop drop = catalog(Map.of("coconut", d)).require("coconut");

        assertThat(drop.drinkId()).isEqualTo(9L);
        assertThat(drop.price()).isEqualByComparingTo("9.90");
        assertThat(drop.options()).containsEntry("SIZE", "L").containsEntry("TEMP", "HOT");
        assertThat(drop.name().getZh()).isEqualTo("9.9元生椰拿铁");
    }

    @Test
    void mistakesAndSwitchedOffDropsAreLeftOutAndTheOthersStillWork() {
        FlashProperties.Drop noDrink = coconut();
        noDrink.setDrinkId(null);
        FlashProperties.Drop badTime = coconut();
        badTime.setDailyAt("25:00");
        FlashProperties.Drop pastMidnight = coconut();
        pastMidnight.setDailyAt("23:50");
        pastMidnight.setMinutes(30);
        FlashProperties.Drop free = coconut();
        free.setPrice(BigDecimal.ZERO);
        FlashProperties.Drop off = coconut();
        off.setEnabled(false);
        Map<String, FlashProperties.Drop> drops = new LinkedHashMap<>();
        drops.put("no-drink", noDrink);
        drops.put("bad-time", badTime);
        drops.put("past-midnight", pastMidnight);
        drops.put("free", free);
        drops.put("off", off);
        drops.put("Bad_Key", coconut());
        drops.put("coconut", coconut());

        DropCatalog catalog = catalog(drops);

        assertThat(catalog.drops()).extracting(Drop::key).containsExactly("coconut");
        assertThatThrownBy(() -> catalog.require("off"))
                .isInstanceOf(BizException.class)
                .extracting("code").isEqualTo(ResultCode.NOT_FOUND.getCode());
    }

    @Test
    void aRunIsUpcomingThenLiveThenOverAndIsNamedByDayAndTime() {
        Drop drop = catalog(Map.of("coconut", coconut())).require("coconut");
        ZonedDateTime before = ZonedDateTime.of(2026, 12, 14, 14, 59, 59, 0, SHANGHAI);
        ZonedDateTime opening = before.plusSeconds(1);
        ZonedDateTime closing = opening.plusMinutes(30);

        DropWindow w = DropWindow.today(drop, before);

        assertThat(w.instance()).isEqualTo("coconut:20261214:1500");
        assertThat(w.upcoming(before)).isTrue();
        assertThat(w.live(before)).isFalse();
        assertThat(w.live(opening)).isTrue();
        assertThat(w.live(closing.minusNanos(1))).isTrue();
        assertThat(w.live(closing)).isFalse();
        assertThat(w.nextStart(before)).isEqualTo(opening);
        assertThat(w.nextStart(closing)).isEqualTo(opening.plusDays(1));
    }

    @Test
    void movingTheStartTimeMakesAFreshRun() {
        FlashProperties.Drop d = coconut();
        FlashProperties props = new FlashProperties();
        props.getDrops().put("coconut", d);
        DropCatalog catalog = new DropCatalog(props);
        ZonedDateTime now = ZonedDateTime.of(2026, 12, 14, 10, 0, 0, 0, SHANGHAI);
        String first = DropWindow.today(catalog.require("coconut"), now).instance();

        d.setDailyAt("10:01");

        assertThat(DropWindow.today(catalog.require("coconut"), now).instance())
                .isEqualTo("coconut:20261214:1001")
                .isNotEqualTo(first);
    }

    private static DropCatalog catalog(Map<String, FlashProperties.Drop> drops) {
        FlashProperties props = new FlashProperties();
        props.getDrops().putAll(drops);
        return new DropCatalog(props);
    }

    static FlashProperties.Drop coconut() {
        FlashProperties.Drop d = new FlashProperties.Drop();
        d.setNameEn("Coconut Latte for ¥9.9");
        d.setNameZh("9.9元生椰拿铁");
        d.setDrinkId(9L);
        d.setPrice(new BigDecimal("9.9"));
        d.setCups(50);
        d.setDailyAt("15:00");
        d.setMinutes(30);
        return d;
    }
}
