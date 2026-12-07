package com.atlas.common.enums;

/**
 * Order lifecycle states (SRS section 6.3).
 *
 * <pre>
 * CREATED --pay--> PAID --prepare--> PREPARING --ready--> READY --pickup(code)--> PICKED_UP
 * CREATED --cancel / timeout--> CANCELLED
 * PAID --refund (before the barista starts)--> REFUNDED
 * </pre>
 *
 * PICKED_UP, CANCELLED and REFUNDED are terminal.
 */
public enum OrderStatus {
    CREATED,
    PAID,
    PREPARING,
    READY,
    PICKED_UP,
    CANCELLED,
    REFUNDED
}
