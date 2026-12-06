package com.atlas.user.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("t_coupon")
public class Coupon {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private String code;

    private BigDecimal discountAmount;

    private BigDecimal minSpend;

    private LocalDateTime expireTime;

    /** UNUSED / USED / EXPIRED */
    private String status;

    private LocalDateTime createTime;
}
