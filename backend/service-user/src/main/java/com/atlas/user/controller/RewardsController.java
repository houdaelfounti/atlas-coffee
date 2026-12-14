package com.atlas.user.controller;

import com.atlas.common.auth.Caller;
import com.atlas.common.constant.AuthHeaders;
import com.atlas.common.dto.BeansEarnedDTO;
import com.atlas.common.dto.GrantDTO;
import com.atlas.common.dto.GrantRequest;
import com.atlas.common.result.Result;
import com.atlas.user.service.RewardsService;
import com.atlas.user.vo.RedeemVO;
import com.atlas.user.vo.RewardsVO;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;

/**
 * Atlas Rewards. /me, /join and /redeem are routed by the gateway (identity from X-User-Id);
 * /earn is internal, called by service-order at pickup, and has no gateway route.
 */
@RestController
@RequestMapping("/rewards")
@RequiredArgsConstructor
public class RewardsController {

    private final RewardsService rewardsService;

    @GetMapping("/me")
    public Result<RewardsVO> me(@RequestHeader(value = AuthHeaders.USER_ID, required = false) Long userId) {
        return Result.ok(rewardsService.status(Caller.requireUser(userId)));
    }

    @PostMapping("/join")
    public Result<RewardsVO> join(@RequestHeader(value = AuthHeaders.USER_ID, required = false) Long userId) {
        return Result.ok(rewardsService.join(Caller.requireUser(userId)));
    }

    /** requestId: chosen by the client per redeem intent, so a double click spends beans only once. */
    @PostMapping("/redeem/{code}")
    public Result<RedeemVO> redeem(@RequestHeader(value = AuthHeaders.USER_ID, required = false) Long userId,
                                   @PathVariable String code,
                                   @RequestParam(required = false) String requestId) {
        return Result.ok(rewardsService.redeem(Caller.requireUser(userId), code, requestId));
    }

    @PostMapping("/earn")
    public Result<BeansEarnedDTO> earn(@RequestParam Long userId, @RequestParam String orderNo,
                                       @RequestParam BigDecimal amount,
                                       @RequestParam(defaultValue = "100") int boost) {
        return Result.ok(rewardsService.earn(userId, orderNo, amount, boost));
    }

    /**
     * Internal (service-promo's advent doors, service-order's offer gifts; not routed by the gateway):
     * bonus beans and/or a coupon, once per ref.
     */
    @PostMapping("/grant")
    public Result<GrantDTO> grant(@RequestBody GrantRequest request) {
        return Result.ok(rewardsService.grant(request));
    }
}
