package com.atlas.user.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Wallet top-up rules, bound from atlas.wallet.* (see application.yml for the values in use). */
@Data
@ConfigurationProperties(prefix = "atlas.wallet")
public class WalletProperties {

    /** A top-up that would take the balance above this is refused (BR-36). */
    private BigDecimal maxBalance = new BigDecimal("2000.00");

    /** How many past top-ups the wallet page shows. */
    private int historySize = 10;

    /** The only amounts that can be topped up, each with its bonus. */
    private List<Option> options = new ArrayList<>();

    public void setMaxBalance(BigDecimal maxBalance) {
        this.maxBalance = money(maxBalance);
    }

    public Optional<Option> option(BigDecimal amount) {
        return amount == null ? Optional.empty()
                : options.stream().filter(o -> o.getAmount().compareTo(amount) == 0).findFirst();
    }

    @Data
    public static class Option {
        private BigDecimal amount;
        private BigDecimal bonus = new BigDecimal("0.00");

        // YAML reads 100.00 as the number 100.0; keep money at scale 2 like everywhere else.
        public void setAmount(BigDecimal amount) {
            this.amount = money(amount);
        }

        public void setBonus(BigDecimal bonus) {
            this.bonus = money(bonus);
        }

        public BigDecimal total() {
            return amount.add(bonus);
        }
    }

    private static BigDecimal money(BigDecimal value) {
        return value == null ? null : value.setScale(2, RoundingMode.HALF_UP);
    }
}
