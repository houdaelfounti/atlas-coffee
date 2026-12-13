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

    /** Null for the regular menu; e.g. CHRISTMAS: on sale only while service-promo runs that season (BR-18). */
    private String season;

    private Integer sortOrder;

    private LocalDateTime createTime;
}
