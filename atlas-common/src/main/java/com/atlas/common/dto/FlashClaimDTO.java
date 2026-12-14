package com.atlas.common.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.Map;

/**
 * A cup a customer won in a flash drop, handed to service-order when it turns the claim into an order.
 * service-flash only promises the price; the drink itself is still checked, priced and taken from stock by
 * service-menu, and the difference to the menu price is shown on the order as the flash discount.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class FlashClaimDTO {

    /** The drop's key in configuration, e.g. "coconut". */
    private String drop;

    /** One run of that drop, e.g. "coconut:20261214:1500"; service-order keeps it to return the cup later. */
    private String instance;

    private LocalizedText name;
    private Long drinkId;

    /** The drop's fixed options; empty means the item's defaults. */
    private Map<String, String> options;

    /** What the customer pays for the cup. */
    private BigDecimal price;
}
