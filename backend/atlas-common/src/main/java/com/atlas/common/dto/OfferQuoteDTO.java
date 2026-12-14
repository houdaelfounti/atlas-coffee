package com.atlas.common.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * service-promo's answer for a set of priced lines: the best combination of combos for the customer,
 * their total discount, the gift the order earns (or null) and hints for combos one item away.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class OfferQuoteDTO {

    private List<AppliedOfferDTO> applied = new ArrayList<>();
    private BigDecimal discount;
    private OfferGiftDTO gift;
    private List<OfferHintDTO> hints = new ArrayList<>();
}
