package com.atlas.order.client;

import com.atlas.common.dto.CouponDTO;
import com.atlas.common.result.Result;
import com.atlas.order.client.fallback.CouponClientFallbackFactory;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.math.BigDecimal;

/** Coupon endpoints live in service-user; a separate contextId keeps the two clients apart. */
@FeignClient(name = "service-user", contextId = "couponClient", fallbackFactory = CouponClientFallbackFactory.class)
public interface CouponClient {

    @PostMapping("/coupon/validate")
    Result<CouponDTO> validate(@RequestParam("userId") Long userId,
                               @RequestParam("couponId") Long couponId,
                               @RequestParam("subtotal") BigDecimal subtotal);

    @PostMapping("/coupon/use")
    Result<Boolean> use(@RequestParam("userId") Long userId, @RequestParam("couponId") Long couponId);

    @PostMapping("/coupon/restore/{couponId}")
    Result<Boolean> restore(@PathVariable("couponId") Long couponId);
}
