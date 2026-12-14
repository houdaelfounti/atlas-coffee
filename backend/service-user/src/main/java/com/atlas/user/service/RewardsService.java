package com.atlas.user.service;

import com.atlas.common.dto.BeansEarnedDTO;
import com.atlas.common.dto.GrantDTO;
import com.atlas.common.dto.GrantRequest;
import com.atlas.user.vo.RedeemVO;
import com.atlas.user.vo.RewardsVO;

import java.math.BigDecimal;

/** Atlas Rewards: membership, beans earned on picked-up orders, beans exchanged for coupons. */
public interface RewardsService {

    RewardsVO status(Long userId);

    /** Joins the customer (free) and gives the welcome bonus once. Joining twice changes nothing. */
    RewardsVO join(Long userId);

    /**
     * Exchanges beans for the reward's coupon. A repeated request with the same requestId (a double
     * click, a retry after a lost answer) returns the first result instead of spending again.
     */
    RedeemVO redeem(Long userId, String rewardCode, String requestId);

    /** Internal, from service-order at pickup: credits the order once, whatever happens to retries. */
    default BeansEarnedDTO earn(Long userId, String orderNo, BigDecimal paidAmount) {
        return earn(userId, orderNo, paidAmount, 100);
    }

    /** Internal: credits a picked-up order once; boostPercent is the event bonus recorded at payment (100 = none). */
    BeansEarnedDTO earn(Long userId, String orderNo, BigDecimal paidAmount, int boostPercent);

    /** Internal: a gift (bonus beans and/or a coupon) for a member, given once per ref. */
    GrantDTO grant(GrantRequest request);
}
