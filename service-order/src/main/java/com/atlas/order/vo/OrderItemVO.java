package com.atlas.order.vo;

import java.math.BigDecimal;

public record OrderItemVO(Long drinkId, String drinkName, String size,
                          BigDecimal price, Integer quantity, BigDecimal subTotal) {
}
