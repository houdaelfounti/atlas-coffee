package com.atlas.menu.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;

/** One choice within a group, e.g. MILK / OAT, +3.00. */
@Data
@TableName("t_option_value")
public class OptionValue {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String groupCode;

    private String code;

    private String nameEn;

    private String nameZh;

    private BigDecimal priceDelta;

    private Integer sortOrder;
}
