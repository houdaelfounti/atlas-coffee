package com.atlas.common.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

/**
 * A line priced by service-menu (BR-04): unit price = base price + the chosen options' surcharges.
 * {@code options} holds every option group of the drink, defaults filled in, in display order.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PricedItem {

    private Long drinkId;
    /** Menu category code, e.g. COFFEE or BAKERY: service-promo matches combos by it. */
    private String category;
    private LocalizedText name;
    private List<PricedOption> options;
    private BigDecimal unitPrice;
    private Integer quantity;
    private BigDecimal lineTotal;
}
