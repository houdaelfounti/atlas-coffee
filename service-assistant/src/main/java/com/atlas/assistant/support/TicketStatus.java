package com.atlas.assistant.support;

/**
 * <pre>
 * OPEN --staff reply--> ANSWERED --customer reply--> OPEN
 * OPEN / ANSWERED --close (customer or staff)--> CLOSED
 * </pre>
 * CLOSED is final. OPEN means staff have to act, ANSWERED that the customer has.
 */
public enum TicketStatus {
    OPEN,
    ANSWERED,
    CLOSED
}
