package com.atlas.order.client;

import com.atlas.common.dto.BeansEarnedDTO;
import com.atlas.common.dto.GrantDTO;
import com.atlas.common.dto.GrantRequest;
import com.atlas.common.result.Result;
import com.atlas.order.client.fallback.RewardsClientFallbackFactory;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

import java.math.BigDecimal;

/** Atlas Rewards in service-user. Idempotent per order number (earn) and per ref (grant), so retries are safe. */
@FeignClient(name = "service-user", contextId = "rewardsClient", fallbackFactory = RewardsClientFallbackFactory.class)
public interface RewardsClient {

    @PostMapping("/rewards/earn")
    Result<BeansEarnedDTO> earn(@RequestParam("userId") Long userId, @RequestParam("orderNo") String orderNo,
                                @RequestParam("amount") BigDecimal amount, @RequestParam("boost") int boost);

    /** A gift coupon from an offer (e.g. Bring a Friend), issued at pickup; members only (1015 otherwise). */
    @PostMapping("/rewards/grant")
    Result<GrantDTO> grant(@RequestBody GrantRequest request);
}
