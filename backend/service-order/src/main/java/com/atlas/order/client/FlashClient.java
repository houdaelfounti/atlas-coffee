package com.atlas.order.client;

import com.atlas.common.dto.FlashClaimDTO;
import com.atlas.common.result.Result;
import com.atlas.order.client.fallback.FlashClientFallbackFactory;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * service-flash: turns a customer's won cup into an order (once), and gives the cup back when the order is
 * cancelled, refunded or never created. Without an answer no flash order is placed (the claim cannot be checked).
 */
@FeignClient(name = "service-flash", contextId = "flashClient", fallbackFactory = FlashClientFallbackFactory.class)
public interface FlashClient {

    @PostMapping("/flash/internal/claims/use")
    Result<FlashClaimDTO> use(@RequestParam("instance") String instance, @RequestParam("userId") Long userId,
                              @RequestParam("orderNo") String orderNo);

    @PostMapping("/flash/internal/claims/release")
    Result<Boolean> release(@RequestParam("instance") String instance, @RequestParam("userId") Long userId,
                            @RequestParam("orderNo") String orderNo);
}
