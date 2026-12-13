package com.atlas.promo.event.vo;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * One advent door. state: OPENED, TODAY (can be opened now), MISSED (its day has passed) or LOCKED (later).
 * The gift is only shown once the door is opened, as with a real advent calendar.
 */
public record DoorVO(int day, LocalDate date, String state, GiftVO gift, LocalDateTime openTime) {

    public static final String OPENED = "OPENED";
    public static final String TODAY = "TODAY";
    public static final String MISSED = "MISSED";
    public static final String LOCKED = "LOCKED";
}
