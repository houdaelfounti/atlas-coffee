package com.atlas.promo.advent;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** A door a customer opened. (user_id, event_code, door_day) is unique: each door opens once per customer. */
@Data
@TableName("t_advent_door")
public class AdventDoor {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private String eventCode;

    private Integer doorDay;

    private LocalDate doorDate;

    /** The gift as given (a later change in Nacos does not rewrite history). */
    private Integer beans;

    private String couponCode;

    /** The coupon service-user created, or null. */
    private Long couponId;

    private LocalDateTime openTime;
}
