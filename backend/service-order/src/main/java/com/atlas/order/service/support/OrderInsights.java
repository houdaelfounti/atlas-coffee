package com.atlas.order.service.support;

import com.atlas.common.dto.OrderHistoryDTO;
import com.atlas.common.dto.PopularItemDTO;
import com.atlas.common.dto.StoreHoursDTO;
import com.atlas.order.entity.Order;
import com.atlas.order.mapper.OrderItemMapper;
import com.atlas.order.mapper.OrderMapper;
import com.atlas.order.vo.OrderVO;
import com.atlas.order.vo.StoreStatusVO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Read-only views of orders for other services (service-assistant), in the shared atlas-common contracts.
 * Pickup codes never leave through here.
 */
@Component
@RequiredArgsConstructor
public class OrderInsights {

    private static final int MAX_LIMIT = 50;

    private final OrderMapper orderMapper;
    private final OrderItemMapper orderItemMapper;
    private final OrderAssembler assembler;
    private final StoreClock storeClock;

    /** The customer's latest orders, newest first, with the queue estimate for those still at the bar. */
    public List<OrderHistoryDTO> history(Long userId, int limit) {
        int n = Math.max(1, Math.min(limit, MAX_LIMIT));
        List<Order> orders = orderMapper.selectList(new LambdaQueryWrapper<Order>()
                .eq(Order::getUserId, userId)
                .orderByDesc(Order::getCreateTime)
                .orderByDesc(Order::getId)
                .last("LIMIT " + n));
        return orders.stream().map(o -> toHistory(assembler.toVO(o))).toList();
    }

    public List<PopularItemDTO> popular(int days, int limit) {
        int n = Math.max(1, Math.min(limit, MAX_LIMIT));
        LocalDateTime since = LocalDateTime.now().minusDays(Math.max(1, Math.min(days, 90)));
        return orderItemMapper.popularSince(since, n);
    }

    public StoreHoursDTO store() {
        StoreStatusVO s = storeClock.status();
        return new StoreHoursDTO(s.hours(), s.openHour(), s.closeHour(), s.zone(), s.openNow());
    }

    private static OrderHistoryDTO toHistory(OrderVO o) {
        List<OrderHistoryDTO.Item> items = o.items().stream()
                .map(i -> new OrderHistoryDTO.Item(i.drinkId(), i.drinkName(), i.options(), i.quantity()))
                .toList();
        Integer ahead = o.progress() == null ? null : o.progress().ordersAhead();
        Integer wait = o.progress() == null ? null : o.progress().waitMinutes();
        return new OrderHistoryDTO(o.orderNo(), o.status(), o.createTime(), o.payAmount(), ahead, wait, items);
    }
}
