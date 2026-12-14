package com.atlas.order.client.fallback;

import com.atlas.common.dto.FlashClaimDTO;
import com.atlas.common.result.Result;
import com.atlas.order.client.FlashClient;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

@Component
public class FlashClientFallbackFactory implements FallbackFactory<FlashClient> {

    @Override
    public FlashClient create(Throwable cause) {
        return new FlashClient() {
            @Override
            public Result<FlashClaimDTO> use(String instance, Long userId, String orderNo) {
                return Fallbacks.unavailable("service-flash", "use claim", cause);
            }

            @Override
            public Result<Boolean> release(String instance, Long userId, String orderNo) {
                return Fallbacks.unavailable("service-flash", "release cup", cause);
            }
        };
    }
}
