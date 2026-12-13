package com.atlas.user.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** One change to a member's beans. (kind, refNo) is unique, so the same change cannot happen twice. */
@Data
@TableName("t_bean_ledger")
public class BeanEntry {

    public static final String EARN = "EARN";
    public static final String BONUS = "BONUS";
    public static final String REDEEM = "REDEEM";

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    /** EARN (an order), BONUS (welcome gift or an event gift such as an advent door) or REDEEM (beans exchanged for a coupon). */
    private String kind;

    /** Positive when earned, negative when spent. */
    private Integer beans;

    /** What makes the change unique: the order number, welcome:&lt;user&gt; or redeem:&lt;user&gt;:&lt;request&gt;. */
    private String refNo;

    /** What the Rewards page shows: the order number, WELCOME, ADVENT:&lt;door&gt; or the reward code. */
    private String note;

    /** REDEEM and gifts with a coupon: the coupon it created. */
    private Long couponId;

    private LocalDateTime createTime;
}
