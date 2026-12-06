package com.atlas.order.service.support;

import com.atlas.common.dto.OrderItemRequest;
import com.atlas.common.enums.OrderStatus;
import com.atlas.order.config.OrderProperties;
import com.atlas.order.entity.Order;
import com.atlas.order.entity.OrderItem;
import com.atlas.order.mapper.OrderItemMapper;
import com.atlas.order.vo.OrderItemVO;
import com.atlas.order.vo.OrderVO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Loads order lines and turns entities into the VOs the API returns. Shared by both order services. */
@Component
@RequiredArgsConstructor
public class OrderAssembler {

    private final OrderItemMapper orderItemMapper;
    private final OrderProperties orderProperties;

    public List<OrderItem> items(Order order) {
        return orderItemMapper.selectList(new LambdaQueryWrapper<OrderItem>()
                .eq(OrderItem::getOrderId, order.getId()));
    }

    /** The lines in the shape service-menu expects, e.g. to restore stock on cancel. */
    public List<OrderItemRequest> stockLines(List<OrderItem> items) {
        return items.stream().map(i -> {
            OrderItemRequest line = new OrderItemRequest();
            line.setDrinkId(i.getDrinkId());
            line.setSize(i.getSize());
            line.setQuantity(i.getQuantity());
            return line;
        }).toList();
    }

    public OrderVO toVO(Order order) {
        return toVO(order, items(order));
    }

    /** One query for all lines instead of one per order. */
    public List<OrderVO> toVOs(List<Order> orders) {
        if (orders.isEmpty()) {
            return List.of();
        }
        List<Long> ids = orders.stream().map(Order::getId).toList();
        Map<Long, List<OrderItem>> itemsByOrder = orderItemMapper.selectList(new LambdaQueryWrapper<OrderItem>()
                        .in(OrderItem::getOrderId, ids))
                .stream()
                .collect(Collectors.groupingBy(OrderItem::getOrderId));
        return orders.stream()
                .map(o -> toVO(o, itemsByOrder.getOrDefault(o.getId(), List.of())))
                .toList();
    }

    public OrderVO toVO(Order o, List<OrderItem> items) {
        List<OrderItemVO> itemVOs = items.stream()
                .map(i -> new OrderItemVO(i.getDrinkId(), i.getDrinkName(), i.getSize(),
                        i.getPrice(), i.getQuantity(), i.getSubTotal()))
                .toList();
        return new OrderVO(o.getOrderNo(), o.getUserId(), o.getStatus(),
                o.getTotalAmount(), o.getDiscountAmount(), o.getPayAmount(),
                o.getCouponId(), o.getPickupCode(), o.getCreateTime(), o.getPayTime(), payDeadline(o), itemVOs);
    }

    private LocalDateTime payDeadline(Order o) {
        if (!OrderStatus.CREATED.name().equals(o.getStatus()) || o.getCreateTime() == null) {
            return null;
        }
        return o.getCreateTime().plusMinutes(orderProperties.getTimeoutMinutes());
    }
}
