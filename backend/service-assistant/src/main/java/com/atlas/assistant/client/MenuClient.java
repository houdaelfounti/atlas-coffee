package com.atlas.assistant.client;

import com.atlas.assistant.client.fallback.Fallbacks;
import com.atlas.common.dto.CatalogItemDTO;
import com.atlas.common.result.Result;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.GetMapping;

import java.util.List;

@FeignClient(name = "service-menu", contextId = "assistantMenuClient", fallbackFactory = MenuClient.Fallback.class)
public interface MenuClient {

    /** The whole menu as a flat list (internal endpoint, cached on the menu side). */
    @GetMapping("/menu/catalog")
    Result<List<CatalogItemDTO>> catalog();

    @Component
    class Fallback implements FallbackFactory<MenuClient> {
        @Override
        public MenuClient create(Throwable cause) {
            return () -> Fallbacks.unavailable("service-menu", "catalog", cause);
        }
    }
}
