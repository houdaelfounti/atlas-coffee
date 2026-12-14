package com.atlas.order.client.fallback;

import com.atlas.common.dto.CouponDTO;
import com.atlas.common.result.Result;
import com.atlas.order.client.CouponClient;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

@Component
public class CouponClientFallbackFactory implements FallbackFactory<CouponClient> {

    private static final String SERVICE = "service-user";

    @Override
    public CouponClient create(Throwable cause) {
        return new CouponClient() {
            @Override
            public Result<CouponDTO> validate(Long userId, Long couponId, BigDecimal subtotal) {
                return Fallbacks.unavailable(SERVICE, "validateCoupon", cause);
            }

            @Override
            public Result<Boolean> use(Long userId, Long couponId) {
                return Fallbacks.unavailable(SERVICE, "useCoupon", cause);
            }

            @Override
            public Result<Boolean> restore(Long couponId) {
                return Fallbacks.unavailable(SERVICE, "restoreCoupon", cause);
            }
        };
    }
}
