package com.atlas.user.service.impl;

import com.atlas.common.exception.BizException;
import com.atlas.common.result.ResultCode;
import com.atlas.user.config.WalletProperties;
import com.atlas.user.config.WalletProperties.Option;
import com.atlas.user.entity.TopUp;
import com.atlas.user.entity.User;
import com.atlas.user.mapper.TopUpMapper;
import com.atlas.user.mapper.UserMapper;
import com.atlas.user.service.WalletService;
import com.atlas.user.vo.TopUpVO;
import com.atlas.user.vo.WalletVO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Wallet top-ups. The top-up row comes first and claims the request id (unique key), then one conditional
 * UPDATE adds amount + bonus only if the cap still holds; both in one local transaction, so a refused
 * top-up leaves no row behind and a repeated request id changes nothing.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WalletServiceImpl implements WalletService {

    private static final Pattern REQUEST_ID = Pattern.compile("[A-Za-z0-9-]{1,40}");
    private static final String CUSTOMER = "CUSTOMER";
    private static final String FROZEN = "FROZEN";

    private final UserMapper userMapper;
    private final TopUpMapper topUpMapper;
    private final WalletProperties properties;
    private final TransactionTemplate tx;

    @Override
    public WalletVO wallet(Long userId) {
        User user = requireCustomer(userId);
        BigDecimal balance = user.getWalletBalance();
        List<WalletVO.Option> options = properties.getOptions().stream()
                .map(o -> new WalletVO.Option(o.getAmount(), o.getBonus(), o.total(),
                        balance.add(o.total()).compareTo(properties.getMaxBalance()) <= 0))
                .collect(Collectors.toList());
        List<WalletVO.Entry> history = topUpMapper.selectList(new LambdaQueryWrapper<TopUp>()
                        .eq(TopUp::getUserId, userId)
                        .orderByDesc(TopUp::getId)
                        .last("LIMIT " + Math.max(1, properties.getHistorySize())))
                .stream()
                .map(t -> new WalletVO.Entry(t.getAmount(), t.getBonus(), t.getBalanceAfter(), t.getCreateTime()))
                .collect(Collectors.toList());
        return new WalletVO(balance, properties.getMaxBalance(), options, history);
    }

    @Override
    public TopUpVO topUp(Long userId, BigDecimal amount, String requestId) {
        if (!StringUtils.hasText(requestId) || !REQUEST_ID.matcher(requestId).matches()) {
            throw new BizException(ResultCode.BAD_REQUEST, "requestId must be 1 to 40 letters, digits or dashes");
        }
        Option option = properties.option(amount).orElseThrow(() -> new BizException(ResultCode.BAD_REQUEST,
                "Choose one of the top-up amounts: " + properties.getOptions().stream()
                        .map(o -> "¥" + o.getAmount().stripTrailingZeros().toPlainString())
                        .collect(Collectors.joining(", "))));
        User user = requireCustomer(userId);
        if (FROZEN.equals(user.getStatus())) {
            throw new BizException(ResultCode.USER_FROZEN);
        }
        TopUp done = find(userId, requestId);
        if (done != null) {
            return replay(done);
        }
        try {
            TopUp row = tx.execute(status -> {
                LocalDateTime now = LocalDateTime.now();
                TopUp t = new TopUp();
                t.setUserId(userId);
                t.setRequestId(requestId);
                t.setAmount(option.getAmount());
                t.setBonus(option.getBonus());
                t.setCreateTime(now);
                topUpMapper.insert(t);
                if (userMapper.addToWallet(userId, option.total(), properties.getMaxBalance(), now) == 0) {
                    BigDecimal room = properties.getMaxBalance().subtract(userMapper.selectById(userId).getWalletBalance());
                    throw new BizException(ResultCode.WALLET_LIMIT.getCode(), "Your wallet can hold up to ¥"
                            + properties.getMaxBalance().toPlainString() + ": room for ¥"
                            + room.max(BigDecimal.ZERO).toPlainString() + " more");
                }
                t.setBalanceAfter(userMapper.selectById(userId).getWalletBalance());
                topUpMapper.updateById(t);
                return t;
            });
            log.info("Wallet top-up for user {}: ¥{} + ¥{} bonus -> balance ¥{} (request {})", userId,
                    row.getAmount(), row.getBonus(), row.getBalanceAfter(), requestId);
            return new TopUpVO(row.getAmount(), row.getBonus(), row.getBalanceAfter(), false);
        } catch (DuplicateKeyException e) {
            // The same request id is being or was just processed by another call: answer like it did.
            TopUp again = find(userId, requestId);
            if (again == null) {
                throw e;
            }
            return replay(again);
        }
    }

    private User requireCustomer(Long userId) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new BizException(ResultCode.NOT_FOUND, "User not found");
        }
        if (!CUSTOMER.equals(user.getRole())) {
            throw new BizException(ResultCode.FORBIDDEN, "Wallet top-ups are for customers");
        }
        return user;
    }

    private TopUp find(Long userId, String requestId) {
        return topUpMapper.selectOne(new LambdaQueryWrapper<TopUp>()
                .eq(TopUp::getUserId, userId)
                .eq(TopUp::getRequestId, requestId));
    }

    private TopUpVO replay(TopUp t) {
        log.info("Wallet top-up request {} of user {} repeated: nothing added again", t.getRequestId(), t.getUserId());
        return new TopUpVO(t.getAmount(), t.getBonus(), t.getBalanceAfter(), true);
    }
}
