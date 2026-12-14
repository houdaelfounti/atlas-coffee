package com.atlas.flash.vo;

/**
 * A customer's cup in a run.
 *
 * @param state     HELD (won; the order must be placed before {@code holdUntil}) or USED (in an order)
 * @param holdUntil epoch ms, while HELD
 * @param orderNo   the order the cup is in, once USED
 */
public record MyClaimVO(String state, Long holdUntil, String orderNo) {
}
