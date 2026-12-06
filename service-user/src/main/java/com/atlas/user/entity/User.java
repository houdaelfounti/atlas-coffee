package com.atlas.user.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("t_user")
public class User {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String username;

    private String password;

    /** CUSTOMER / BARISTA / ADMIN */
    private String role;

    /** ACTIVE / FROZEN */
    private String status;

    private BigDecimal walletBalance;

    private String phone;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
