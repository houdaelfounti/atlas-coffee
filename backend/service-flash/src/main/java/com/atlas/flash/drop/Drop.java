package com.atlas.flash.drop;

import com.atlas.common.dto.LocalizedText;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.Map;

/** A checked drop from configuration: what is sold, for how much, how many cups, and when each day. */
public record Drop(String key, int sort, LocalizedText name, LocalizedText tagline,
                   long drinkId, Map<String, String> options, BigDecimal price, int cups,
                   LocalTime dailyAt, int minutes) {
}
