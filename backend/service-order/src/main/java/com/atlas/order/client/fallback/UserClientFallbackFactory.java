package com.atlas.order.client.fallback;

import com.atlas.common.dto.UserInfoDTO;
import com.atlas.common.result.Result;
import com.atlas.order.client.UserClient;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

@Component
public class UserClientFallbackFactory implements FallbackFactory<UserClient> {

    private static final String SERVICE = "service-user";

    @Override
    public UserClient create(Throwable cause) {
        return new UserClient() {
            @Override
            public Result<UserInfoDTO> getById(Long id) {
                return Fallbacks.unavailable(SERVICE, "getById", cause);
            }

            @Override
            public Result<Boolean> deductBalance(Long userId, BigDecimal amount) {
                return Fallbacks.unavailable(SERVICE, "deductBalance", cause);
            }

            @Override
            public Result<Boolean> restoreBalance(Long userId, BigDecimal amount) {
                return Fallbacks.unavailable(SERVICE, "restoreBalance", cause);
            }

            @Override
            public Result<Integer> port() {
                return Fallbacks.unavailable(SERVICE, "port", cause);
            }
        };
    }
}
