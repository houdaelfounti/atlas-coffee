package com.atlas.user.service.impl;

import com.atlas.common.dto.CouponDTO;
import com.atlas.common.exception.BizException;
import com.atlas.common.result.ResultCode;
import com.atlas.user.entity.Coupon;
import com.atlas.user.mapper.CouponMapper;
import com.atlas.user.service.CouponService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class CouponServiceImpl implements CouponService {

    private final CouponMapper couponMapper;

    @Override
    public List<CouponDTO> listByUserId(Long userId) {
        return couponMapper.selectList(new LambdaQueryWrapper<Coupon>()
                        .eq(Coupon::getUserId, userId)
                        .orderByAsc(Coupon::getExpireTime))
                .stream().map(this::toDTO).toList();
    }

    @Override
    public CouponDTO validate(Long userId, Long couponId, BigDecimal subtotal) {
        Coupon coupon = couponMapper.selectById(couponId);
        if (coupon == null) {
            throw new BizException(ResultCode.COUPON_INVALID, "Coupon does not exist");
        }
        if (!coupon.getUserId().equals(userId)) {
            throw new BizException(ResultCode.COUPON_INVALID, "Coupon does not belong to this user");
        }
        if (!"UNUSED".equals(coupon.getStatus())) {
            throw new BizException(ResultCode.COUPON_INVALID, "Coupon has already been used");
        }
        if (coupon.getExpireTime().isBefore(LocalDateTime.now())) {
            throw new BizException(ResultCode.COUPON_INVALID, "Coupon has expired");
        }
        if (subtotal.compareTo(coupon.getMinSpend()) < 0) {
            throw new BizException(ResultCode.COUPON_INVALID,
                    "Coupon requires a minimum spend of " + coupon.getMinSpend());
        }
        return toDTO(coupon);
    }

    @Override
    @Transactional
    public boolean use(Long userId, Long couponId) {
        return couponMapper.update(null, new LambdaUpdateWrapper<Coupon>()
                .eq(Coupon::getId, couponId)
                .eq(Coupon::getUserId, userId)
                .eq(Coupon::getStatus, "UNUSED")
                .set(Coupon::getStatus, "USED")) > 0;
    }

    @Override
    @Transactional
    public boolean restore(Long couponId) {
        return couponMapper.update(null, new LambdaUpdateWrapper<Coupon>()
                .eq(Coupon::getId, couponId)
                .eq(Coupon::getStatus, "USED")
                .set(Coupon::getStatus, "UNUSED")) > 0;
    }

    @Override
    @Transactional
    public CouponDTO issue(Long userId, String code, BigDecimal discount, BigDecimal minSpend,
                           LocalDateTime expireTime) {
        Coupon coupon = new Coupon();
        coupon.setUserId(userId);
        coupon.setCode(code);
        coupon.setDiscountAmount(discount);
        coupon.setMinSpend(minSpend);
        coupon.setExpireTime(expireTime);
        coupon.setStatus("UNUSED");
        coupon.setCreateTime(LocalDateTime.now());
        couponMapper.insert(coupon);
        return toDTO(coupon);
    }

    private CouponDTO toDTO(Coupon c) {
        CouponDTO dto = new CouponDTO();
        dto.setId(c.getId());
        dto.setUserId(c.getUserId());
        dto.setCode(c.getCode());
        dto.setDiscountAmount(c.getDiscountAmount());
        dto.setMinSpend(c.getMinSpend());
        dto.setExpireTime(c.getExpireTime());
        dto.setStatus(c.getStatus());
        return dto;
    }
}