package com.atlas.order.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;

@Data
@TableName("t_order_item")
public class OrderItem {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long orderId;

    private Long drinkId;

    /** Snapshot of the name, options and price at order time (SRS 9 notes): later menu changes don't alter it. */
    private String drinkName;

    private String drinkNameZh;

    /** JSON list of {@link com.atlas.common.dto.PricedOption}, read back by OrderAssembler. */
    private String options;

    private BigDecimal price;

    private Integer quantity;

    private BigDecimal subTotal;
}
