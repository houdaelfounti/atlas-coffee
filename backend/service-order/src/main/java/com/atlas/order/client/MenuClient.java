package com.atlas.order.client;

import com.atlas.common.dto.OrderItemRequest;
import com.atlas.common.dto.PricedItem;
import com.atlas.common.result.Result;
import com.atlas.order.client.fallback.MenuClientFallbackFactory;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.List;

@FeignClient(name = "service-menu", contextId = "menuClient", fallbackFactory = MenuClientFallbackFactory.class)
public interface MenuClient {

    /** Validates every line (exists, on sale, options offered) and returns server-side prices (BR-02, BR-04). */
    @PostMapping("/menu/prices")
    Result<List<PricedItem>> prices(@RequestBody List<OrderItemRequest> items);

    /** All-or-nothing atomic deduction on the menu side. */
    @PostMapping("/menu/stock/deduct")
    Result<Boolean> deductStock(@RequestBody List<OrderItemRequest> items);

    @PostMapping("/menu/stock/restore")
    Result<Boolean> restoreStock(@RequestBody List<OrderItemRequest> items);
}
