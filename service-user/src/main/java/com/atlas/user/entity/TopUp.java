package com.atlas.user.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** One wallet top-up; (userId, requestId) is unique, so a request counts once. */
@Data
@TableName("t_wallet_topup")
public class TopUp {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    /** Chosen by the client per top-up intent (a double click sends the same one). */
    private String requestId;

    private BigDecimal amount;

    private BigDecimal bonus;

    /** The wallet balance right after this top-up; set in the same transaction. */
    private BigDecimal balanceAfter;

    private LocalDateTime createTime;
}
