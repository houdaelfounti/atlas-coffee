package com.atlas.order.vo;

/**
 * Where a paid order stands in the bar's queue.
 *
 * @param ordersAhead orders paid earlier that are not ready yet
 * @param itemsAhead  items in those orders
 * @param waitMinutes rough wait: (items ahead + own items) x atlas.order.prep-seconds-per-item, at least 1
 */
public record OrderProgressVO(int ordersAhead, int itemsAhead, int waitMinutes) {
}
