package com.atlas.order.client.fallback;

import com.atlas.common.dto.BeansEarnedDTO;
import com.atlas.common.dto.GrantDTO;
import com.atlas.common.dto.GrantRequest;
import com.atlas.common.result.Result;
import com.atlas.order.client.RewardsClient;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

@Component
public class RewardsClientFallbackFactory implements FallbackFactory<RewardsClient> {

    @Override
    public RewardsClient create(Throwable cause) {
        return new RewardsClient() {
            @Override
            public Result<BeansEarnedDTO> earn(Long userId, String orderNo, BigDecimal amount, int boost) {
                return Fallbacks.unavailable("service-user", "rewards earn", cause);
            }

            @Override
            public Result<GrantDTO> grant(GrantRequest request) {
                return Fallbacks.unavailable("service-user", "offer gift", cause);
            }
        };
    }
}
