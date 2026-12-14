package com.atlas.user.vo;

import java.math.BigDecimal;

/** The result of a top-up. repeated = this request id was already done; nothing was added again. */
public record TopUpVO(BigDecimal amount, BigDecimal bonus, BigDecimal balance, boolean repeated) {
}
