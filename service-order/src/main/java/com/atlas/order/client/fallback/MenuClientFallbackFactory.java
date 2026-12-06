package com.atlas.order.client.fallback;

import com.atlas.common.dto.OrderItemRequest;
import com.atlas.common.dto.PricedItem;
import com.atlas.common.result.Result;
import com.atlas.order.client.MenuClient;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class MenuClientFallbackFactory implements FallbackFactory<MenuClient> {

    private static final String SERVICE = "service-menu";

    @Override
    public MenuClient create(Throwable cause) {
        return new MenuClient() {
            @Override
            public Result<List<PricedItem>> prices(List<OrderItemRequest> items) {
                return Fallbacks.unavailable(SERVICE, "prices", cause);
            }

            @Override
            public Result<Boolean> deductStock(List<OrderItemRequest> items) {
                return Fallbacks.unavailable(SERVICE, "deductStock", cause);
            }

            @Override
            public Result<Boolean> restoreStock(List<OrderItemRequest> items) {
                return Fallbacks.unavailable(SERVICE, "restoreStock", cause);
            }
        };
    }
}
