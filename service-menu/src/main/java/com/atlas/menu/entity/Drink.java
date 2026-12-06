package com.atlas.menu.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("t_drink")
public class Drink {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String name;

    private String description;

    private String imageUrl;

    private String category;

    /** S / M / L */
    private String size;

    private BigDecimal price;

    /** Daily stock counted in cups */
    private Integer stock;

    private Boolean onSale;

    private LocalDateTime createTime;
}
