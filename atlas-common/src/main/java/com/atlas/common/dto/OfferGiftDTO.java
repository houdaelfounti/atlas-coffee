package com.atlas.common.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * A coupon an order earns for the next visit (e.g. "buy 2 drinks, get ¥5 off next time"). service-order
 * records it when the order is placed and asks service-user to issue it at pickup, for members only.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class OfferGiftDTO {

    private String offerCode;
    private LocalizedText offerName;
    private String couponCode;
    private LocalizedText couponName;
    private BigDecimal discount;
    private BigDecimal minSpend;
    private int validDays;
}
