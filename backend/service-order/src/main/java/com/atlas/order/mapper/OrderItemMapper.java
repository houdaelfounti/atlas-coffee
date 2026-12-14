package com.atlas.order.mapper;

import com.atlas.common.dto.PopularItemDTO;
import com.atlas.order.entity.OrderItem;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

public interface OrderItemMapper extends BaseMapper<OrderItem> {

    /** Items ordered since {@code since} across all customers, most first. Cancelled and refunded orders don't count. */
    @Select("SELECT i.drink_id AS drinkId, SUM(i.quantity) AS quantity"
            + " FROM t_order_item i JOIN t_order o ON o.id = i.order_id"
            + " WHERE o.create_time >= #{since} AND o.status NOT IN ('CANCELLED', 'REFUNDED')"
            + " GROUP BY i.drink_id ORDER BY quantity DESC, i.drink_id LIMIT #{limit}")
    List<PopularItemDTO> popularSince(@Param("since") LocalDateTime since, @Param("limit") int limit);
}
