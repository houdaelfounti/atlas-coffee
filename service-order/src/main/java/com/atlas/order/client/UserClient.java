package com.atlas.order.client;

import com.atlas.common.dto.UserInfoDTO;
import com.atlas.common.result.Result;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/** service-user, resolved by name through Nacos + LoadBalancer (no host:port in code). */
@FeignClient(name = "service-user", contextId = "userClient")
public interface UserClient {

    @GetMapping("/user/{id}")
    Result<UserInfoDTO> getById(@PathVariable("id") Long id);
}
