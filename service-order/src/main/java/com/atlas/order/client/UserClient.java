package com.atlas.order.client;

import com.atlas.common.dto.UserInfoDTO;
import com.atlas.common.result.Result;
import com.atlas.order.client.fallback.UserClientFallbackFactory;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.math.BigDecimal;

/** service-user, resolved by name through Nacos + LoadBalancer (no host:port in code). */
@FeignClient(name = "service-user", contextId = "userClient", fallbackFactory = UserClientFallbackFactory.class)
public interface UserClient {

    @GetMapping("/user/{id}")
    Result<UserInfoDTO> getById(@PathVariable("id") Long id);

    /** Atomic on the user side; answers INSUFFICIENT_BALANCE (1007) when the wallet is too low (BR-08). */
    @PostMapping("/user/wallet/deduct")
    Result<Boolean> deductBalance(@RequestParam("userId") Long userId, @RequestParam("amount") BigDecimal amount);

    @PostMapping("/user/wallet/restore")
    Result<Boolean> restoreBalance(@RequestParam("userId") Long userId, @RequestParam("amount") BigDecimal amount);

    /** Load-balancing demo: answers the port of whichever service-user instance got the call. */
    @GetMapping("/user/port")
    Result<Integer> port();
}
