package com.atlas.promo.controller;

import com.atlas.common.auth.Caller;
import com.atlas.common.constant.AuthHeaders;
import com.atlas.common.result.Result;
import com.atlas.promo.advent.AdventService;
import com.atlas.promo.event.EventService;
import com.atlas.promo.event.vo.AdventVO;
import com.atlas.promo.event.vo.DoorVO;
import com.atlas.promo.event.vo.EventVO;
import com.atlas.promo.offer.OfferService;
import com.atlas.promo.offer.vo.OfferVO;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Public through the gateway (/api/promo/...): the identity comes from the gateway's X-User-Id header. */
@RestController
@RequestMapping("/promo")
@RequiredArgsConstructor
public class PromoController {

    private final EventService eventService;
    private final AdventService adventService;
    private final OfferService offerService;

    /** The event running today (theme, banner, double-beans day), or null when there is none. */
    @GetMapping("/events/current")
    public Result<EventVO> current() {
        return Result.ok(eventService.current());
    }

    @GetMapping("/advent")
    public Result<AdventVO> advent(@RequestHeader(value = AuthHeaders.USER_ID, required = false) Long userId) {
        return Result.ok(adventService.calendar(Caller.requireUser(userId)));
    }

    /** Opens today's door; the day is in the path so a click just before midnight cannot open the next one. */
    @PostMapping("/advent/open/{day}")
    public Result<DoorVO> open(@RequestHeader(value = AuthHeaders.USER_ID, required = false) Long userId,
                               @PathVariable int day) {
        return Result.ok(adventService.open(Caller.requireUser(userId), day));
    }

    /** Combos and gift offers for the menu, with whether each applies right now. */
    @GetMapping("/offers")
    public Result<List<OfferVO>> offers() {
        return Result.ok(offerService.list());
    }
}
