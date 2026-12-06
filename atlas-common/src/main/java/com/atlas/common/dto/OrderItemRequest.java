package com.atlas.common.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class OrderItemRequest {

    @NotNull
    private Long drinkId;

    @NotNull
    private String size;

    @NotNull
    @Min(1)
    private Integer quantity;
}
