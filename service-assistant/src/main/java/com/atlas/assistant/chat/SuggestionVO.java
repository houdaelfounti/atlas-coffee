package com.atlas.assistant.chat;

import com.atlas.common.dto.LocalizedText;

import java.math.BigDecimal;
import java.util.Map;

/**
 * A drink card in the chat. Built from service-menu's data only, so name and price are always the real
 * ones whatever the language model wrote.
 *
 * @param options suggested choices to pre-select (the customer's usual), or null for the item's defaults
 */
public record SuggestionVO(Long drinkId, LocalizedText name, String image, BigDecimal price,
                           LocalizedText reason, Map<String, String> options) {
}
