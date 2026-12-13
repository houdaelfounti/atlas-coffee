package com.atlas.assistant.client;

import com.atlas.assistant.client.fallback.Fallbacks;
import com.atlas.common.dto.OrderHistoryDTO;
import com.atlas.common.dto.PopularItemDTO;
import com.atlas.common.dto.StoreHoursDTO;
import com.atlas.common.result.Result;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

/** service-order's internal read endpoints (not reachable through the gateway). */
@FeignClient(name = "service-order", contextId = "assistantOrderClient", fallbackFactory = OrderClient.Fallback.class)
public interface OrderClient {

    @GetMapping("/internal/orders/history")
    Result<List<OrderHistoryDTO>> history(@RequestParam("userId") Long userId, @RequestParam("limit") int limit);

    @GetMapping("/internal/orders/popular")
    Result<List<PopularItemDTO>> popular(@RequestParam("days") int days, @RequestParam("limit") int limit);

    @GetMapping("/internal/store")
    Result<StoreHoursDTO> store();

    @Component
    class Fallback implements FallbackFactory<OrderClient> {
        @Override
        public OrderClient create(Throwable cause) {
            return new OrderClient() {
                @Override
                public Result<List<OrderHistoryDTO>> history(Long userId, int limit) {
                    return Fallbacks.unavailable("service-order", "history", cause);
                }

                @Override
                public Result<List<PopularItemDTO>> popular(int days, int limit) {
                    return Fallbacks.unavailable("service-order", "popular", cause);
                }

                @Override
                public Result<StoreHoursDTO> store() {
                    return Fallbacks.unavailable("service-order", "store", cause);
                }
            };
        }
    }
}
