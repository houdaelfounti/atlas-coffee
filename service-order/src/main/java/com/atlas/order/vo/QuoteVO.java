package com.atlas.order.vo;

import com.atlas.common.dto.AppliedOfferDTO;
import com.atlas.common.dto.OfferGiftDTO;
import com.atlas.common.dto.OfferHintDTO;

import java.math.BigDecimal;
import java.util.List;

/**
 * The answer of POST /order/quote: what the cart would cost right now, before a coupon, with prices from
 * service-menu and offers from service-promo. Nothing is reserved or changed.
 *
 * @param total             subtotal - offerDiscount; a coupon comes off this (its minimum spend counts it too).
 * @param offersUnavailable service-promo did not answer: the cart is priced without offers, and an order placed
 *                          now would be too.
 */
public record QuoteVO(BigDecimal subtotal, List<AppliedOfferDTO> offers, BigDecimal offerDiscount, BigDecimal total,
                      OfferGiftDTO gift, List<OfferHintDTO> hints, boolean offersUnavailable) {
}
