package com.atlas.order.client;

import com.atlas.common.dto.OfferLine;
import com.atlas.common.dto.OfferQuoteDTO;
import com.atlas.common.result.Result;
import com.atlas.order.client.fallback.PromoClientFallbackFactory;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.List;

/**
 * service-promo: the bean boost for an order paid now (200 on a double-beans day, else 100) and the offers
 * for a set of priced lines. Neither may block an order: callers fall back to no boost and full price.
 */
@FeignClient(name = "service-promo", contextId = "promoClient", fallbackFactory = PromoClientFallbackFactory.class)
public interface PromoClient {

    @GetMapping("/promo/internal/boost")
    Result<Integer> boost();

    @PostMapping("/promo/internal/offers/quote")
    Result<OfferQuoteDTO> quoteOffers(@RequestBody List<OfferLine> lines);
}
