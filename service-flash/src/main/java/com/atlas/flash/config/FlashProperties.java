package com.atlas.flash.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * atlas.flash.* from application.yml, overridden live by Nacos Config (service-flash.yaml). Drops are a map,
 * so Nacos can change one field of one drop (its time, price or number of cups) without repeating the rest.
 */
@Data
@ConfigurationProperties(prefix = "atlas.flash")
public class FlashProperties {

    /**
     * Sentinel flow rule "flashGrab": grabs per second this instance accepts from all customers together.
     * Above it a customer is told to tap again; the service stays responsive however big the crowd.
     */
    private int grabQps = 200;

    /** Sentinel hot-parameter rule on "flashGrab": taps per second one customer may make. */
    private int tapsPerSecond = 2;

    /** A won cup is held this long for its order to be placed; then it goes back to the pool. */
    private int claimSeconds = 120;

    /** Time zone of the store: drop times are local times there. */
    private String zone = "Asia/Shanghai";

    private Map<String, Drop> drops = new LinkedHashMap<>();

    @Data
    public static class Drop {
        private boolean enabled = true;
        private int sort;
        private String nameEn;
        private String nameZh;
        private String taglineEn;
        private String taglineZh;
        /** The menu item sold in the drop. */
        private Long drinkId;
        /** Fixed options of the cup (group -> value); groups not named take the item's defaults. */
        private Map<String, String> options = new LinkedHashMap<>();
        /** What a cup costs in the drop. */
        private BigDecimal price;
        /** Cups in each run of the drop. */
        private int cups;
        /**
         * Start time every day, HH:mm in {@link #zone}. A run is identified by its date and this time, so
         * moving the time (for example in Nacos for a demo) starts a fresh run with all its cups.
         */
        private String dailyAt;
        /** How long a run stays open. */
        private int minutes = 30;
    }
}
