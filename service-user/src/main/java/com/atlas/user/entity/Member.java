package com.atlas.user.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** An Atlas Rewards member. Created when the customer joins; the user id is the key. */
@Data
@TableName("t_member")
public class Member {

    @TableId(value = "user_id", type = IdType.INPUT)
    private Long userId;

    /** Spendable balance. Changed only by one conditional UPDATE at a time (MemberMapper). */
    private Integer beans;

    /** Everything ever earned (orders and bonuses), never reduced. */
    private Integer lifetimeBeans;

    private LocalDateTime joinTime;

    private LocalDateTime updateTime;
}
