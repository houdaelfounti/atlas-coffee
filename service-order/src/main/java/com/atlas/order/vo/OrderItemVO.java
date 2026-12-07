package com.atlas.order.vo;

import com.atlas.common.dto.LocalizedText;
import com.atlas.common.dto.PricedOption;

import java.math.BigDecimal;
import java.util.List;

/** One order line as the customer and the barista see it; {@code price} is the unit price with options. */
public record OrderItemVO(Long drinkId, LocalizedText drinkName, List<PricedOption> options,
                          BigDecimal price, Integer quantity, BigDecimal subTotal) {
}
