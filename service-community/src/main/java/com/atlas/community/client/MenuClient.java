package com.atlas.community.client;

import com.atlas.common.dto.OrderItemRequest;
import com.atlas.common.dto.PricedItem;
import com.atlas.common.result.Result;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.List;

/**
 * A shared drink card is checked like an order line: the item exists, is on sale (and in season), and
 * offers every chosen option. The answer gives the names and the price shown on the card.
 */
@FeignClient(name = "service-menu", contextId = "communityMenuClient", fallbackFactory = MenuClient.Fallback.class)
public interface MenuClient {

    @PostMapping("/menu/prices")
    Result<List<PricedItem>> prices(@RequestBody List<OrderItemRequest> items);

    @Component
    class Fallback implements FallbackFactory<MenuClient> {
        @Override
        public MenuClient create(Throwable cause) {
            return items -> Fallbacks.unavailable("service-menu", "prices", cause);
        }
    }
}
