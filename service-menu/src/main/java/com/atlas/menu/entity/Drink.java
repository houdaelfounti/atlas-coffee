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

    /** t_category.code */
    private String category;

    private String nameEn;

    private String nameZh;

    private String descEn;

    private String descZh;

    /** Art key; the front end draws the picture. */
    private String image;

    /** Comma-separated, e.g. NEW,BEST_SELLER */
    private String tags;

    /** Base price; chosen options add their surcharge. */
    private BigDecimal price;

    /** Items left today, whatever the options. */
    private Integer stock;

    private Boolean onSale;

    private Integer sortOrder;

    private LocalDateTime createTime;
}
