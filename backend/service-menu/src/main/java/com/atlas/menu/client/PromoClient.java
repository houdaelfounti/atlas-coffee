package com.atlas.menu.client;

import com.atlas.common.result.Result;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;

import java.util.List;

/** service-promo, by service name through LoadBalancer: which menu seasons are on sale today. */
@FeignClient(name = "service-promo", contextId = "promoClient")
public interface PromoClient {

    @GetMapping("/promo/internal/seasons")
    Result<List<String>> seasons();
}
