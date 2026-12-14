package com.atlas.common.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/** A combo applied to an order: which one, how many times, and how much it took off in total. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AppliedOfferDTO {

    private String code;
    private LocalizedText name;
    private int times;
    private BigDecimal discount;
}
