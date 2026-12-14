package com.atlas.order.service.support;

import com.atlas.common.dto.OfferLine;
import com.atlas.common.dto.OfferQuoteDTO;
import com.atlas.common.dto.PricedItem;
import com.atlas.order.client.PromoClient;
import com.atlas.order.client.Remote;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Asks service-promo which offers apply to lines service-menu has priced (BR-20). An order never waits for or
 * fails because of a promotion (BR-22): if service-promo cannot answer, the order is priced without offers,
 * the answer says so and the log line is the demo evidence. That is the safe side for the store (the customer
 * sees the full price before paying and can cancel), the opposite of seasonal items, which fail closed.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OfferPricing {

    private final PromoClient promoClient;

    /** The offers for these lines, or null when service-promo did not answer. */
    public OfferQuoteDTO quote(List<PricedItem> priced, BigDecimal subtotal, String forWhat) {
        List<OfferLine> lines = priced.stream()
                .map(p -> new OfferLine(p.getDrinkId(), p.getCategory(), p.getUnitPrice(), p.getQuantity()))
                .toList();
        OfferQuoteDTO quote;
        try {
            quote = Remote.call("service-promo", () -> promoClient.quoteOffers(lines));
        } catch (RuntimeException e) {
            log.warn("{}: priced without offers, service-promo unavailable ({})", forWhat, e.getMessage());
            return null;
        }
        if (quote == null) {
            log.warn("{}: priced without offers, service-promo sent no answer", forWhat);
            return null;
        }
        // Belt and braces: whatever service-promo says, offers never make an order cost less than nothing.
        BigDecimal discount = quote.getDiscount() == null ? BigDecimal.ZERO : quote.getDiscount();
        quote.setDiscount(discount.max(BigDecimal.ZERO).min(subtotal).setScale(2, java.math.RoundingMode.HALF_UP));
        if (quote.getApplied() == null) {
            quote.setApplied(new ArrayList<>());
        }
        if (quote.getHints() == null) {
            quote.setHints(new ArrayList<>());
        }
        return quote;
    }
}
