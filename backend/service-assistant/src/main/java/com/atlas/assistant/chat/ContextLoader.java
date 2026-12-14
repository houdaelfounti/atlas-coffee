package com.atlas.assistant.chat;

import com.atlas.assistant.client.MenuClient;
import com.atlas.assistant.client.OrderClient;
import com.atlas.assistant.client.Remote;
import com.atlas.assistant.config.AssistantProperties;
import com.atlas.common.dto.OrderHistoryDTO;
import com.atlas.common.exception.BizException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.function.Supplier;

/** Loads a {@link CustomerContext} over Feign: menu (service-menu), orders, popular items and hours (service-order). */
@Slf4j
@Component
@RequiredArgsConstructor
public class ContextLoader {

    private static final int POPULAR_DAYS = 7;
    private static final int POPULAR_LIMIT = 5;

    private final MenuClient menuClient;
    private final OrderClient orderClient;
    private final AssistantProperties properties;

    public CustomerContext load(Long userId) {
        List<OrderHistoryDTO> orders = orNull("order history", () -> Remote.call("service-order",
                () -> orderClient.history(userId, properties.getHistoryOrders())));
        return new CustomerContext(userId,
                orEmpty("menu", () -> Remote.call("service-menu", menuClient::catalog)),
                orders == null ? List.of() : orders, orders != null,
                orEmpty("popular items", () -> Remote.call("service-order",
                        () -> orderClient.popular(POPULAR_DAYS, POPULAR_LIMIT))),
                orNull("store hours", () -> Remote.call("service-order", orderClient::store)));
    }

    private <T> List<T> orEmpty(String what, Supplier<List<T>> call) {
        List<T> result = orNull(what, call);
        return result == null ? List.of() : result;
    }

    private <T> T orNull(String what, Supplier<T> call) {
        try {
            return call.get();
        } catch (BizException e) {
            log.warn("Assistant answers without the {}: {}", what, e.getMessage());
            return null;
        }
    }
}
