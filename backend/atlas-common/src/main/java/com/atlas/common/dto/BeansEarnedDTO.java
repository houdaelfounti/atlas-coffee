package com.atlas.common.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** service-user's answer when service-order credits a picked-up order to Atlas Rewards. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class BeansEarnedDTO {

    /** False if the customer has not joined Atlas Rewards; then beans is 0. */
    private boolean member;

    /** Beans this order earned. The same number again if the order was already credited. */
    private int beans;

    /** The member's level when the beans were earned (GREEN or GOLD); null for non-members. */
    private String level;

    public static BeansEarnedDTO notMember() {
        return new BeansEarnedDTO(false, 0, null);
    }
}
