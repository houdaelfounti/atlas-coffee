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

    /** Coupons an advent door or a gift offer can give, by coupon code. */
    private Map<String, CouponSpec> coupons = new LinkedHashMap<>();

    /** Combos and gift offers by key (study, family, ...). A map too, so Nacos can change one field. */
    private Map<String, Offer> offers = new LinkedHashMap<>();

    /** Sets of menu items the offers' slots refer to, by key (coffee, drink, kids, pastry, ...). */
    private Map<String, ItemGroup> itemGroups = new LinkedHashMap<>();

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

    /**
     * A combo (a set of items for a discount) or a gift (a coupon for the next visit when the order has
     * enough items). Combos are applied automatically, the best combination for the customer (BR-20).
     */
    @Data
    public static class Offer {

        private boolean enabled = true;

        /** COMBO or GIFT. */
        private String kind = "COMBO";

        /** Display order. */
        private int sort = 100;

        private String nameEn;
        private String nameZh;
        private String descEn;
        private String descZh;

        /** Hours of the day it applies, in the store's time zone: from (inclusive) to (exclusive). */
        private int fromHour = 0;
        private int toHour = 24;

        /** COMBO: fixed amount off each set. */
        private BigDecimal amountOff = BigDecimal.ZERO;

        /** COMBO: percent off the items of each set; a slot can override it (100 = that item free). */
        private int percentOff;

        /** COMBO: how many sets one order can get. */
        private int maxPerOrder = 1;

        /** COMBO: the items one set needs. GIFT: the items the order needs, e.g. 2 from "drink". */
        private List<Slot> slots = new ArrayList<>();

        /** GIFT: the coupon (a key of {@code coupons}) a member gets at pickup. */
        private String giftCoupon;

        /** A ready-made set for the menu's "Add the set" button. */
        private List<Pick> suggestion = new ArrayList<>();
    }

    @Data
    public static class Slot {
        /** A key of {@code item-groups}. */
        private String group;
        private int count = 1;
        /** Overrides the offer's percentOff for the items of this slot, e.g. 100 for a free Babyccino. */
        private Integer percentOff;
    }

    /** Menu items an offer slot accepts: any item of these categories, plus these item ids. */
    @Data
    public static class ItemGroup {
        /** What to add, for hints: "a pastry" / "一份烘焙". */
        private String labelEn;
        private String labelZh;
        private List<String> categories = new ArrayList<>();
        private List<Long> ids = new ArrayList<>();
    }

    @Data
    public static class Pick {
        private Long drinkId;
        private int quantity = 1;
        private Map<String, String> options = new LinkedHashMap<>();
    }
}
