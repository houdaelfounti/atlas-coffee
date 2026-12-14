package com.atlas.common.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class CouponDTO {

    private Long id;
    private Long userId;
    private String code;
    private BigDecimal discountAmount;
    private BigDecimal minSpend;
    private LocalDateTime expireTime;
    private String status;
}
