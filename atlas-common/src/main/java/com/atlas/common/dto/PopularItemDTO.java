package com.atlas.common.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** How many of one item were ordered recently, across all customers (service-order, internal). */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PopularItemDTO {

    private Long drinkId;
    private Integer quantity;
}
