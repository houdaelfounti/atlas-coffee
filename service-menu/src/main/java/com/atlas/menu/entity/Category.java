package com.atlas.menu.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("t_category")
public class Category {

    @TableId(type = IdType.INPUT)
    private String code;

    private String nameEn;

    private String nameZh;

    private Integer sortOrder;
}
