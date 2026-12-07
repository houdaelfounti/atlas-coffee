package com.atlas.common.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.Map;

/** One line of an order as the client sends it. Prices never come from here (BR-04). */
@Data
public class OrderItemRequest {

    @NotNull
    private Long drinkId;

    @NotNull
    @Min(1)
    private Integer quantity;

    /**
     * Chosen value per option group, e.g. {"SIZE": "L", "TEMP": "ICED", "MILK": "OAT"}.
     * Groups left out take the drink's default. Stock ignores options: a Large Latte is one Latte.
     */
    @Size(max = 10)
    private Map<String, String> options;
}
