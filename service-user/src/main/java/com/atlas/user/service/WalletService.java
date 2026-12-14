package com.atlas.user.service;

import com.atlas.user.vo.TopUpVO;
import com.atlas.user.vo.WalletVO;

import java.math.BigDecimal;

/** Wallet top-ups (BR-35, BR-36): fixed amounts with a bonus, once per request id, never above the cap. */
public interface WalletService {

    WalletVO wallet(Long userId);

    TopUpVO topUp(Long userId, BigDecimal amount, String requestId);
}
