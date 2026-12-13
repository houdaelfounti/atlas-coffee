package com.atlas.promo.controller;

import com.atlas.common.result.Result;
import com.atlas.promo.event.EventCalendar;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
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
}
