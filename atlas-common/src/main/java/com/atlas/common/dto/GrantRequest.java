package com.atlas.common.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * A gift for an Atlas Rewards member from another service (service-promo's advent doors, service-order's
 * offer gifts at pickup): bonus beans, a coupon, or both. {@code ref} makes it unique: service-user grants each ref once, so a repeated call
 * returns the first result instead of giving the gift again.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class GrantRequest {

    private Long userId;

    /** Unique per gift, e.g. advent:CHRISTMAS_2026:3:1 (event, door, user). */
    private String ref;

    /** What the member's bean history shows, e.g. ADVENT:3. */
    private String note;

    /** Bonus beans, 0 for none. Bonus beans can be spent but do not count towards Gold. */
    private int beans;

    /** Coupon to issue, or null: code, discount, minimum spend and days it stays valid. */
    private String couponCode;
    private BigDecimal couponDiscount;
    private BigDecimal couponMinSpend;
    private int couponValidDays;
}
