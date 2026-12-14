package com.atlas.order.entity;

import com.atlas.common.enums.OrderStatus;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("t_order")
public class Order {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String orderNo;

    private Long userId;

    private Long storeId;

    /** OrderStatus enum name */
    private String status;

    private BigDecimal totalAmount;

    private BigDecimal discountAmount;

    private BigDecimal payAmount;

    private Long couponId;

    /** 4-digit pickup code, issued at payment (BR-11) */
    private String pickupCode;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    private LocalDateTime payTime;

    private LocalDateTime prepareTime;

    private LocalDateTime readyTime;

    private LocalDateTime pickupTime;

    private LocalDateTime refundTime;

    /** Beans credited at pickup; null until service-user confirmed it (see RewardsCreditor). */
    private Integer beansEarned;

    /** Event bean boost recorded at payment (200 = double beans); null before payment. */
    private Integer beanBoost;

    /** Taken off by combos (BR-20), before the coupon. */
    private BigDecimal offerDiscount;

    /** JSON list of the combos applied (AppliedOfferDTO), or null. */
    private String offers;

    /** JSON of the coupon the order earns at pickup (OfferGiftDTO), or null. */
    private String gift;

    /** PENDING, GIVEN or SKIPPED; null when the order earns no gift. */
    private String giftState;

    /** The coupon service-user issued for the gift. */
    private Long giftCouponId;

    /** The flash-drop run the order's cup came from, or null for a normal order. */
    private String flashDrop;

    /** Giving the cup back after cancel/refund: DONE, PENDING (retried), or null (nothing to give back yet). */
    private String flashRelease;
}
