package com.atlas.common.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/** One chosen option of a priced line, e.g. group SIZE, code L, "Large / 大杯", +4.00. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PricedOption {

    private String group;
    private String code;
    private LocalizedText name;
    private BigDecimal priceDelta;
}
