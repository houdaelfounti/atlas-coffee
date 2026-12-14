package com.atlas.order.client.fallback;

import com.atlas.common.dto.OfferLine;
import com.atlas.common.dto.OfferQuoteDTO;
import com.atlas.common.result.Result;
import com.atlas.order.client.PromoClient;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class PromoClientFallbackFactory implements FallbackFactory<PromoClient> {

    @Override
    public PromoClient create(Throwable cause) {
        return new PromoClient() {
            @Override
            public Result<Integer> boost() {
                return Fallbacks.unavailable("service-promo", "bean boost", cause);
            }

            @Override
            public Result<OfferQuoteDTO> quoteOffers(List<OfferLine> lines) {
                return Fallbacks.unavailable("service-promo", "offers quote", cause);
            }
        };
    }
}
