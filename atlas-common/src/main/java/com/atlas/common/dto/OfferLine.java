package com.atlas.common.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * One priced order line as service-promo sees it when it applies offers (service-order sends them).
 * The unit price comes from service-menu, options included, never from the client (BR-04).
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class OfferLine {

    private Long drinkId;
    private String category;
    private BigDecimal unitPrice;
    private int quantity;
}
