package com.atlas.community.client;

import com.atlas.common.dto.UserInfoDTO;
import com.atlas.common.result.Result;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/** Before a post or comment: the account exists and is not frozen, and the name to show with it. */
@FeignClient(name = "service-user", contextId = "communityUserClient", fallbackFactory = UserClient.Fallback.class)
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
