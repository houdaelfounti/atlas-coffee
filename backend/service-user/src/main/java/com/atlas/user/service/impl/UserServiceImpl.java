package com.atlas.user.service.impl;

import com.atlas.common.dto.UserInfoDTO;
import com.atlas.common.exception.BizException;
import com.atlas.common.result.ResultCode;
import com.atlas.common.util.JwtUtil;
import com.atlas.user.dto.LoginRequest;
import com.atlas.user.entity.User;
import com.atlas.user.mapper.UserMapper;
import com.atlas.user.service.UserService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;

    @Override
    public Map<String, Object> login(LoginRequest request) {
        User user = userMapper.selectOne(new LambdaQueryWrapper<User>()
                .eq(User::getUsername, request.getUsername()));
        if (user == null || !passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            throw new BizException(ResultCode.UNAUTHORIZED, "Incorrect username or password");
        }
        // A FROZEN user can still log in. The order service rejects their orders (BR-07).
        String token = jwtUtil.createToken(user.getId(), user.getUsername(), user.getRole());
        Map<String, Object> result = new HashMap<>();
        result.put("token", token);
        result.put("user", toDTO(user));
        return result;
    }

    @Override
    public UserInfoDTO getById(Long userId) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new BizException(ResultCode.NOT_FOUND, "User not found");
        }
        return toDTO(user);
    }

    @Override
    public UserInfoDTO getByUsername(String username) {
        User user = userMapper.selectOne(new LambdaQueryWrapper<User>()
                .eq(User::getUsername, username));
        if (user == null) {
            throw new BizException(ResultCode.NOT_FOUND, "User not found");
        }
        return toDTO(user);
    }

    @Override
    public BigDecimal getBalance(Long userId) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new BizException(ResultCode.NOT_FOUND, "User not found");
        }
        return user.getWalletBalance();
    }

    /**
     * Atomic deduction: one SQL statement checks the balance and subtracts in the same step,
     * so two simultaneous payments can never both succeed on the same money.
     */
    @Override
    @Transactional
    public boolean deductBalance(Long userId, BigDecimal amount) {
        requirePositive(amount);
        int updated = userMapper.update(null, new LambdaUpdateWrapper<User>()
                .eq(User::getId, userId)
                .ge(User::getWalletBalance, amount)
                .setSql("wallet_balance = wallet_balance - {0}", amount));
        if (updated == 0) {
            // Either the user does not exist or the balance is too low.
            if (userMapper.selectById(userId) == null) {
                throw new BizException(ResultCode.NOT_FOUND, "User not found");
            }
            throw new BizException(ResultCode.INSUFFICIENT_BALANCE);
        }
        return true;
    }

    @Override
    @Transactional
    public boolean restoreBalance(Long userId, BigDecimal amount) {
        requirePositive(amount);
        return userMapper.update(null, new LambdaUpdateWrapper<User>()
                .eq(User::getId, userId)
                .setSql("wallet_balance = wallet_balance + {0}", amount)) > 0;
    }

    private void requirePositive(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            throw new BizException(ResultCode.BAD_REQUEST, "Amount must be positive");
        }
    }

    private UserInfoDTO toDTO(User user) {
        return new UserInfoDTO(
                user.getId(),
                user.getUsername(),
                user.getRole(),
                user.getStatus(),
                user.getWalletBalance(),
                user.getPhone());
    }
}