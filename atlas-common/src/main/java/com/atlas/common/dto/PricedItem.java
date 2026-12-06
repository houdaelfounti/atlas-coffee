package com.atlas.common.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class PricedItem {

    private Long drinkId;
    private String name;
    private String size;
    private BigDecimal price;
    private Integer quantity;
    private BigDecimal lineTotal;
}
