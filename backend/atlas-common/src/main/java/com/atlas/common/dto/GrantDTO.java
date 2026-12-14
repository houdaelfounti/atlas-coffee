package com.atlas.common.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Answer to a {@link GrantRequest}. {@code repeated} is true when the ref had already been granted. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class GrantDTO {

    private int beans;

    /** The coupon the gift created, or null. */
    private CouponDTO coupon;

    /** The member's bean balance afterwards. */
    private int balance;

    private boolean repeated;
}
