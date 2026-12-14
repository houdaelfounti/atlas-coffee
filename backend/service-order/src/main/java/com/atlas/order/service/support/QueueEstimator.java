package com.atlas.order.service.support;

import com.atlas.order.config.OrderProperties;
import com.atlas.order.entity.Order;
import com.atlas.order.entity.OrderItem;
import com.atlas.order.mapper.OrderItemMapper;
import com.atlas.order.mapper.OrderMapper;
import com.atlas.order.vo.OrderProgressVO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.context.scope.refresh.RefreshScopeRefreshedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

import static com.atlas.common.enums.OrderStatus.PAID;
import static com.atlas.common.enums.OrderStatus.PREPARING;

/**
 * The customer's "2 orders ahead of you, ready in about 5 min". The bar works in payment order, so the
 * orders ahead are those paid earlier that are still PAID or PREPARING. The time per item comes from
 * atlas.order.prep-seconds-per-item, which Nacos Config can change while the service runs.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class QueueEstimator {

    private final OrderMapper orderMapper;
    private final OrderItemMapper orderItemMapper;
    private final OrderProperties orderProperties;

    private int lastSecondsPerItem;

    @PostConstruct
    void init() {
        lastSecondsPerItem = orderProperties.getPrepSecondsPerItem();
    }

    /** Null unless the order is waiting at the bar (PAID or PREPARING). */
    public OrderProgressVO estimate(Order order, List<OrderItem> ownItems) {
        boolean waiting = PAID.name().equals(order.getStatus()) || PREPARING.name().equals(order.getStatus());
        if (!waiting || order.getPayTime() == null) {
            return null;
        }
        // Paid earlier; the id breaks ties between orders paid in the same instant.
        List<Order> ahead = orderMapper.selectList(new LambdaQueryWrapper<Order>()
                .select(Order::getId)
                .in(Order::getStatus, PAID.name(), PREPARING.name())
                .and(w -> w.lt(Order::getPayTime, order.getPayTime())
                        .or(t -> t.eq(Order::getPayTime, order.getPayTime()).lt(Order::getId, order.getId()))));
        int itemsAhead = 0;
        if (!ahead.isEmpty()) {
            List<Long> ids = new ArrayList<>(ahead.size());
            ahead.forEach(o -> ids.add(o.getId()));
            itemsAhead = orderItemMapper.selectList(new LambdaQueryWrapper<OrderItem>()
                            .select(OrderItem::getQuantity)
                            .in(OrderItem::getOrderId, ids))
                    .stream().mapToInt(OrderItem::getQuantity).sum();
        }
        int ownCount = ownItems.stream().mapToInt(OrderItem::getQuantity).sum();
        long seconds = (long) (itemsAhead + ownCount) * orderProperties.getPrepSecondsPerItem();
        int minutes = (int) Math.max(1, (seconds + 59) / 60);
        return new OrderProgressVO(ahead.size(), itemsAhead, minutes);
    }

    /** Demo evidence for the Nacos Config refresh, like the store hours: one line when the value changes. */
    @EventListener(RefreshScopeRefreshedEvent.class)
    public synchronized void onConfigRefresh() {
        int now = orderProperties.getPrepSecondsPerItem();
        if (now != lastSecondsPerItem) {
            log.info("Prep time changed from Nacos Config: {} s -> {} s per item", lastSecondsPerItem, now);
            lastSecondsPerItem = now;
        }
    }
}
