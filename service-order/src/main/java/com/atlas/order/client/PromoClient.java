package com.atlas.order.client;

import com.atlas.common.result.Result;
import com.atlas.order.client.fallback.PromoClientFallbackFactory;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;

/** service-promo: the bean boost for an order paid now (200 on a double-beans day, else 100). */
@FeignClient(name = "service-promo", contextId = "promoClient", fallbackFactory = PromoClientFallbackFactory.class)
public interface PromoClient {

    @GetMapping("/promo/internal/boost")
    Result<Integer> boost();
}
