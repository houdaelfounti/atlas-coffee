package com.atlas.order.service.support;

import com.atlas.order.client.FlashClient;
import com.atlas.order.client.Remote;
import com.atlas.order.entity.Order;
import com.atlas.order.mapper.OrderMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * BR-34: when a flash order is cancelled, refunded or times out, its cup goes back to the drop. service-flash
 * gives a cup back once per order, so a retry is harmless. If it cannot be reached the order is marked
 * {@code flash_release = PENDING} and {@link #retryPending} tries again later; the order's own state never waits.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class FlashReleaser {

    public static final String PENDING = "PENDING";
    public static final String DONE = "DONE";
    private static final String SERVICE_FLASH = "service-flash";

    private final FlashClient flashClient;
    private final OrderMapper orderMapper;

    /** After the order's status change: gives its cup back or leaves it for the retry job. */
    public void release(Order order) {
        if (order.getFlashDrop() == null) {
            return;
        }
        boolean done = giveBack(order.getFlashDrop(), order.getUserId(), order.getOrderNo());
        orderMapper.update(null, new LambdaUpdateWrapper<Order>()
                .eq(Order::getOrderNo, order.getOrderNo())
                .set(Order::getFlashRelease, done ? DONE : PENDING));
    }

    /** Gives the cup of an order back; false (and logged) if service-flash could not be reached. */
    public boolean giveBack(String instance, Long userId, String orderNo) {
        try {
            Boolean released = Remote.call(SERVICE_FLASH, () -> flashClient.release(instance, userId, orderNo));
            log.info("Flash cup of order {} {}", orderNo, Boolean.TRUE.equals(released)
                    ? "back in drop " + instance : "was already back in drop " + instance);
            return true;
        } catch (RuntimeException e) {
            log.warn("Flash cup of order {} not returned yet ({}); the retry job will try again", orderNo, e.getMessage());
            return false;
        }
    }

    /** Cups of closed flash orders that could not be returned before. Returns how many went back now. */
    public int retryPending() {
        List<Order> pending = orderMapper.selectList(new LambdaQueryWrapper<Order>()
                .eq(Order::getFlashRelease, PENDING));
        int done = 0;
        for (Order order : pending) {
            if (giveBack(order.getFlashDrop(), order.getUserId(), order.getOrderNo())) {
                orderMapper.update(null, new LambdaUpdateWrapper<Order>()
                        .eq(Order::getOrderNo, order.getOrderNo())
                        .eq(Order::getFlashRelease, PENDING)
                        .set(Order::getFlashRelease, DONE));
                done++;
            }
        }
        return done;
    }
}
