package com.atlas.user.service;

import com.atlas.common.dto.CouponDTO;

import java.math.BigDecimal;
import java.util.List;

public interface CouponService {

    List<CouponDTO> listByUserId(Long userId);

    CouponDTO validate(Long userId, Long couponId, BigDecimal subtotal);

    boolean use(Long userId, Long couponId);

    boolean restore(Long couponId);
}