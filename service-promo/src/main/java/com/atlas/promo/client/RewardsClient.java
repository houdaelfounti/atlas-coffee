package com.atlas.promo.client;

import com.atlas.common.dto.GrantDTO;
import com.atlas.common.dto.GrantRequest;
import com.atlas.common.result.Result;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

/**
 * Atlas Rewards in service-user, by service name through LoadBalancer. The grant is idempotent per ref,
 * so calling it again after a lost answer or a crash never gives the gift twice.
 */
@FeignClient(name = "service-user", contextId = "rewardsClient")
public interface RewardsClient {

    @PostMapping("/rewards/grant")
    Result<GrantDTO> grant(@RequestBody GrantRequest request);
}
