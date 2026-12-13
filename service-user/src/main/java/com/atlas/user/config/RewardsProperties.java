package com.atlas.user.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Atlas Rewards rules, bound from atlas.rewards.* (see application.yml for the values in use). */
@Data
@ConfigurationProperties(prefix = "atlas.rewards")
public class RewardsProperties {

    /** Beans given once when a customer joins. */
    private int welcomeBonus = 50;

    /** Beans earned from orders in the last qualifying-days that make a member Gold. */
    private int goldThreshold = 500;

    /** Gold members earn this many percent more beans per order (20 = 1.2 beans per yuan). */
    private int goldBonusPercent = 20;

    /** The window for the level: only beans earned from orders in these last days count. */
    private int qualifyingDays = 365;

    /** How many ledger entries the Rewards page shows. */
    private int historySize = 20;

    /** What beans can be exchanged for. Each reward becomes a normal coupon (BR-05 applies at checkout). */
    private List<Reward> catalogue = new ArrayList<>();

    public Optional<Reward> reward(String code) {
        return catalogue.stream().filter(r -> r.getCode().equalsIgnoreCase(code)).findFirst();
    }

    @Data
    public static class Reward {
        /** Also the code of the coupon it creates. */
        private String code;
        private String nameEn;
        private String nameZh;
        private int cost;
        private BigDecimal discount;
        private BigDecimal minSpend = BigDecimal.ZERO;
        private int validDays = 30;
    }
}
