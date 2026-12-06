package com.atlas.common.enums;

/**
 * Order lifecycle states (SRS section 6.3).
 *
 * <pre>
 * CREATED --pay--> PAID --prepare--> PREPARING --ready--> READY --pickup(code)--> PICKED_UP
 * CREATED --cancel / timeout--> CANCELLED
 * </pre>
 *
 * PICKED_UP and CANCELLED are terminal.
 */
public enum OrderStatus {
    CREATED,
    PAID,
    PREPARING,
    READY,
    PICKED_UP,
    CANCELLED
}
