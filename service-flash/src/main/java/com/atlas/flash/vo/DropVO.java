package com.atlas.flash.vo;

import com.atlas.common.dto.LocalizedText;

import java.math.BigDecimal;
import java.util.Map;

/**
 * Today's run of a drop as a customer sees it. Times are epoch milliseconds; {@code serverTime} lets the
 * front end count down with the server's clock instead of the phone's.
 *
 * @param status         UPCOMING, LIVE, SOLD_OUT or ENDED
 * @param nextStartsAt   today's start while upcoming, tomorrow's once today's run has started
 * @param soldOutSeconds how long the cups lasted, once sold out (null before)
 * @param mine           the caller's claim in this run, or null
 */
public record DropVO(String key, String instance, LocalizedText name, LocalizedText tagline,
                     long drinkId, Map<String, String> options, BigDecimal price, int cups, int cupsLeft,
                     String status, long startsAt, long endsAt, long nextStartsAt, Double soldOutSeconds,
                     long serverTime, MyClaimVO mine) {
}
