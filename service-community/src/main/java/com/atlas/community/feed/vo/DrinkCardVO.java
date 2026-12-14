package com.atlas.community.feed.vo;

import com.atlas.common.dto.LocalizedText;
import com.atlas.common.dto.PricedOption;

import java.math.BigDecimal;
import java.util.List;

/**
 * A shared drink as service-menu priced it when it was posted: the item, every option (defaults included;
 * the front end shows only the ones that differ from today's defaults) and the unit price then. "Order
 * this" opens the item in the menu with the same options, at today's price.
 */
public record DrinkCardVO(Long drinkId, LocalizedText name, List<PricedOption> options, BigDecimal unitPrice) {
}
