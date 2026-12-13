package com.atlas.promo.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The event calendar. Defaults are in application.yml; Nacos Config (service-promo.yaml) overrides single
 * fields live, e.g. {@code atlas.promo.events.christmas.end}. Events and coupons are maps on purpose:
 * Spring merges maps from several sources, while a list from Nacos would replace the whole list.
 * Dates are ISO strings (2026-12-24) and parsed by EventCalendar, which logs and skips an invalid event.
 */
@Data
@ConfigurationProperties(prefix = "atlas.promo")
public class PromoProperties {

    /** The store's time zone: an event day starts at midnight there. */
    private String zone = "Asia/Shanghai";

    /** By key (christmas, spring-festival, ...). */
    private Map<String, Event> events = new LinkedHashMap<>();

    /** Coupons an advent door can give, by coupon code. */
    private Map<String, CouponSpec> coupons = new LinkedHashMap<>();

    @Data
    public static class Event {

        /** Off: no theme, no doors, no seasonal menu, no boost, whatever the dates. */
        private boolean enabled = true;

        /** Stable id stored with opened doors, e.g. CHRISTMAS_2026. Keep it when moving the dates. */
        private String code;

        /** Front-end theme, e.g. christmas. */
        private String theme;

        /** Menu items tagged with this season are on sale only while the event runs, e.g. CHRISTMAS. */
        private String season;

        private String nameEn;
        private String nameZh;
        private String taglineEn;
        private String taglineZh;

        /** First and last day, inclusive, in the store's time zone. */
        private String start;
        private String end;

        /** Days on which paid orders earn boostPercent of the usual beans. */
        private List<String> doubleBeans = new ArrayList<>();
        private int boostPercent = 200;

        /** One door per day from the start day: door 1 opens on the start day. */
        private List<Door> doors = new ArrayList<>();
    }

    /** A door's gift: bonus beans, a coupon (a key of {@code coupons}), or both. */
    @Data
    public static class Door {
        private int beans;
        private String coupon;
    }

    @Data
    public static class CouponSpec {
        private String nameEn;
        private String nameZh;
        private BigDecimal discount;
        private BigDecimal minSpend = BigDecimal.ZERO;
        private int validDays = 3;
    }
}
