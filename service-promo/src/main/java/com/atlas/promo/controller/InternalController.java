package com.atlas.promo.controller;

import com.atlas.common.dto.OfferLine;
import com.atlas.common.dto.OfferQuoteDTO;
import com.atlas.common.result.Result;
import com.atlas.promo.event.EventCalendar;
import com.atlas.promo.offer.OfferService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;

/** For other services only: the gateway has no route to /promo/internal/**. */
@RestController
@RequestMapping("/promo/internal")
@RequiredArgsConstructor
public class InternalController {

    private final EventCalendar calendar;
    private final OfferService offerService;

    /** Menu seasons on sale today (service-menu), e.g. ["CHRISTMAS"]. */
    @GetMapping("/seasons")
    public Result<List<String>> seasons() {
        return Result.ok(new ArrayList<>(calendar.activeSeasons()));
    }

    /** Bean boost for an order paid now (service-order): 200 on a double-beans day, else 100. */
    @GetMapping("/boost")
    public Result<Integer> boost() {
        return Result.ok(calendar.boostToday());
    }

    /**
     * Offers for priced lines (service-order, for a cart quote and when placing an order): the best
     * combination of combos, the gift the order earns and hints. Prices come from service-menu via service-order.
     */
    @PostMapping("/offers/quote")
    public Result<OfferQuoteDTO> quoteOffers(@RequestBody List<OfferLine> lines) {
        return Result.ok(offerService.quote(lines));
    }
}
