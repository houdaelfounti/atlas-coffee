package com.atlas.promo;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;

/** A clock the tests move by hand. */
public class TestClock extends Clock {

    private static final ZoneId SHANGHAI = ZoneId.of("Asia/Shanghai");

    private volatile Instant now = Instant.now();

    /** Sets "now" to this Shanghai local time, e.g. 2026-12-16T10:00. */
    public void at(String shanghaiTime) {
        now = LocalDateTime.parse(shanghaiTime).atZone(SHANGHAI).toInstant();
    }

    @Override
    public ZoneId getZone() {
        return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
        return this;
    }

    @Override
    public Instant instant() {
        return now;
    }
}
