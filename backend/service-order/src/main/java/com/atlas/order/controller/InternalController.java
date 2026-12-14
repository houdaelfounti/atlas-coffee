package com.atlas.order.controller;

import com.atlas.common.dto.OrderHistoryDTO;
import com.atlas.common.dto.PopularItemDTO;
import com.atlas.common.dto.StoreHoursDTO;
import com.atlas.common.result.Result;
import com.atlas.order.service.support.OrderInsights;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Internal read endpoints for other services (service-assistant). The gateway only forwards
 * /api/order/**, so nothing under /internal can be reached from outside.
 */
@RestController
@RequestMapping("/internal")
@RequiredArgsConstructor
public class InternalController {

    private final OrderInsights insights;

    @GetMapping("/orders/history")
    public Result<List<OrderHistoryDTO>> history(@RequestParam Long userId,
                                                 @RequestParam(defaultValue = "10") int limit) {
        return Result.ok(insights.history(userId, limit));
    }

    @GetMapping("/orders/popular")
    public Result<List<PopularItemDTO>> popular(@RequestParam(defaultValue = "7") int days,
                                                @RequestParam(defaultValue = "5") int limit) {
        return Result.ok(insights.popular(days, limit));
    }

    @GetMapping("/store")
    public Result<StoreHoursDTO> store() {
        return Result.ok(insights.store());
    }
}
