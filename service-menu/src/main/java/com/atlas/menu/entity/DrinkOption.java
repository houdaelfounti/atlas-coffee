package com.atlas.menu.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/** A group a drink offers: which of its values are allowed and which one applies when none is chosen. */
@Data
@TableName("t_drink_option")
public class DrinkOption {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long drinkId;

    private String groupCode;

    /** Allowed value codes, comma-separated */
    private String valueCodes;

    private String defaultCode;
}
