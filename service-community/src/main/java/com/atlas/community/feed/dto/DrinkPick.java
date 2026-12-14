package com.atlas.community.feed.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.Map;

/** A drink to share: the item and its chosen options, e.g. {"SIZE": "L", "MILK": "OAT"}; checked by service-menu. */
public record DrinkPick(@NotNull Long drinkId, @Size(max = 10) Map<String, String> options) {
}
