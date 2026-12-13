package com.atlas.order.client.fallback;

import com.atlas.common.result.Result;
import com.atlas.order.client.PromoClient;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

@Component
public class PromoClientFallbackFactory implements FallbackFactory<PromoClient> {

    @Override
    public PromoClient create(Throwable cause) {
        return () -> Fallbacks.unavailable("service-promo", "bean boost", cause);
    }
}
