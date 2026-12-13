package com.atlas.promo.event;

import com.atlas.common.dto.LocalizedText;
import com.atlas.promo.config.PromoProperties.Door;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;

/** One event from the configuration, with its dates parsed and checked. Immutable: a snapshot of the config. */
public record SeasonEvent(String key, String code, String theme, String season, LocalizedText name,
                          LocalizedText tagline, LocalDate start, LocalDate end, Set<LocalDate> doubleBeans,
                          int boostPercent, List<Door> doors) {

    public boolean runsOn(LocalDate date) {
        return !date.isBefore(start) && !date.isAfter(end);
    }

    /** 1 on the first day. */
    public int dayOf(LocalDate date) {
        return (int) ChronoUnit.DAYS.between(start, date) + 1;
    }

    public int days() {
        return dayOf(end);
    }

    public LocalDate dateOf(int day) {
        return start.plusDays(day - 1L);
    }

    /** Doors that fall inside the event: door n opens on day n. */
    public int doorCount() {
        return Math.min(doors.size(), days());
    }

    /** BR-19: the boost for orders paid on this date; 100 means none. */
    public int boostOn(LocalDate date) {
        return runsOn(date) && doubleBeans.contains(date) ? boostPercent : 100;
    }
}
