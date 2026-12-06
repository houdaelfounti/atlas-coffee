package com.atlas.user.service;

import com.atlas.common.dto.UserInfoDTO;
import com.atlas.user.dto.LoginRequest;

import java.math.BigDecimal;
import java.util.Map;

public interface UserService {

    Map<String, Object> login(LoginRequest request);

    UserInfoDTO getById(Long userId);

    UserInfoDTO getByUsername(String username);

    BigDecimal getBalance(Long userId);

    /** Deduct balance; returns true on success. */
    boolean deductBalance(Long userId, BigDecimal amount);

    /** Restore balance (compensation). */
    boolean restoreBalance(Long userId, BigDecimal amount);
}
