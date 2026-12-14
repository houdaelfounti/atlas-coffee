package com.atlas.user.mapper;

import com.atlas.user.entity.User;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public interface UserMapper extends BaseMapper<User> {

    /**
     * Wallet top-up as one conditional UPDATE: 0 rows when the result would pass the cap, so two top-ups at
     * the same moment can never take a wallet above it together (BR-36).
     */
    @Update("UPDATE t_user SET wallet_balance = wallet_balance + #{amount}, update_time = #{now} "
            + "WHERE id = #{userId} AND wallet_balance + #{amount} <= #{max}")
    int addToWallet(@Param("userId") Long userId, @Param("amount") BigDecimal amount,
                    @Param("max") BigDecimal max, @Param("now") LocalDateTime now);
}
