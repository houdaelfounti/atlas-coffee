package com.atlas.menu.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/** A kind of customisation, e.g. SIZE or MILK. */
@Data
@TableName("t_option_group")
public class OptionGroup {

    @TableId(type = IdType.INPUT)
    private String code;

    private String nameEn;

    private String nameZh;

    private Integer sortOrder;
}
