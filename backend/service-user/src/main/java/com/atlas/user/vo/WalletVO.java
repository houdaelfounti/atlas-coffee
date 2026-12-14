package com.atlas.user.vo;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** The wallet page: balance, the amounts that can be topped up now, and the last top-ups. */
public record WalletVO(BigDecimal balance, BigDecimal maxBalance, List<Option> options, List<Entry> history) {

    /** allowed = false when this top-up would take the balance above maxBalance. */
    public record Option(BigDecimal amount, BigDecimal bonus, BigDecimal total, boolean allowed) {
    }

    public record Entry(BigDecimal amount, BigDecimal bonus, BigDecimal balanceAfter, LocalDateTime time) {
    }
}
