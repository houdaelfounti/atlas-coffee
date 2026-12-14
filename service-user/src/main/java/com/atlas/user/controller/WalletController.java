package com.atlas.user.controller;

import com.atlas.common.auth.Caller;
import com.atlas.common.constant.AuthHeaders;
import com.atlas.common.result.Result;
import com.atlas.user.service.WalletService;
import com.atlas.user.vo.TopUpVO;
import com.atlas.user.vo.WalletVO;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;

/**
 * The customer's wallet: balance, top-up amounts and history, and top-ups. Routed by the gateway
 * (/api/wallet, /api/wallet/top-up); identity from X-User-Id. The internal deduct/restore calls stay
 * under /user/wallet/* and are not routed.
 */
@RestController
@RequestMapping("/wallet")
@RequiredArgsConstructor
public class WalletController {

    private final WalletService walletService;

    @GetMapping
    public Result<WalletVO> wallet(@RequestHeader(value = AuthHeaders.USER_ID, required = false) Long userId) {
        return Result.ok(walletService.wallet(Caller.requireUser(userId)));
    }

    /** requestId: chosen by the client per top-up, so a double click adds the money only once. */
    @PostMapping("/top-up")
    public Result<TopUpVO> topUp(@RequestHeader(value = AuthHeaders.USER_ID, required = false) Long userId,
                                 @RequestParam BigDecimal amount,
                                 @RequestParam String requestId) {
        return Result.ok(walletService.topUp(Caller.requireUser(userId), amount, requestId));
    }
}
