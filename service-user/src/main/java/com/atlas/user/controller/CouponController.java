package com.atlas.user.controller;

import com.atlas.common.dto.CouponDTO;
import com.atlas.common.result.Result;
import com.atlas.user.service.CouponService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;

@RestController
@RequestMapping("/coupon")
@RequiredArgsConstructor
public class CouponController {

    private final CouponService couponService;

    @GetMapping("/user/{userId}")
    public Result<List<CouponDTO>> listByUser(@PathVariable Long userId) {
        return Result.ok(couponService.listByUserId(userId));
    }

    @PostMapping("/validate")
    public Result<CouponDTO> validate(@RequestParam Long userId,
                                      @RequestParam Long couponId,
                                      @RequestParam BigDecimal subtotal) {
        return Result.ok(couponService.validate(userId, couponId, subtotal));
    }

    @PostMapping("/use")
    public Result<Boolean> use(@RequestParam Long userId, @RequestParam Long couponId) {
        return Result.ok(couponService.use(userId, couponId));
    }

    @PostMapping("/restore/{couponId}")
    public Result<Boolean> restore(@PathVariable Long couponId) {
        return Result.ok(couponService.restore(couponId));
    }
}