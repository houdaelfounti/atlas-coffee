package com.atlas.flash.drop;

import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Today's run of a drop. {@code instance} names the run in Redis ("coconut:20261214:1500"): a new day, or a
 * new start time, is a new run with all its cups.
 */
public record DropWindow(Drop drop, String instance, ZonedDateTime startsAt, ZonedDateTime endsAt) {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HHmm");

    public static DropWindow today(Drop drop, ZonedDateTime now) {
        ZonedDateTime start = now.toLocalDate().atTime(drop.dailyAt()).atZone(now.getZone());
        String instance = drop.key() + ":" + DAY.format(start) + ":" + TIME.format(start);
        return new DropWindow(drop, instance, start, start.plusMinutes(drop.minutes()));
    }

    public boolean upcoming(ZonedDateTime now) {
        return now.isBefore(startsAt);
    }

    public boolean live(ZonedDateTime now) {
        return !now.isBefore(startsAt) && now.isBefore(endsAt);
    }

    /** When the next run starts: today's if it has not started yet, otherwise tomorrow's. */
    public ZonedDateTime nextStart(ZonedDateTime now) {
        return now.isBefore(startsAt) ? startsAt : startsAt.plusDays(1);
    }
}
