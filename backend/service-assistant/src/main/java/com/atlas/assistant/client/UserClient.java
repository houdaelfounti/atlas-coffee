package com.atlas.assistant.client;

import com.atlas.assistant.client.fallback.Fallbacks;
import com.atlas.common.dto.UserInfoDTO;
import com.atlas.common.result.Result;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/** Only to put the customer's and staff member's names on support tickets. */
@FeignClient(name = "service-user", contextId = "assistantUserClient", fallbackFactory = UserClient.Fallback.class)
public interface UserClient {

    @GetMapping("/user/{id}")
    Result<UserInfoDTO> getById(@PathVariable("id") Long id);

    @Component
    class Fallback implements FallbackFactory<UserClient> {
        @Override
        public UserClient create(Throwable cause) {
            return id -> Fallbacks.unavailable("service-user", "getById", cause);
        }
    }
}
