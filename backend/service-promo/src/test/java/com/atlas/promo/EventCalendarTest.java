package com.atlas.promo;

import com.atlas.promo.config.PromoProperties;
import com.atlas.promo.config.PromoProperties.Door;
import com.atlas.promo.config.PromoProperties.Event;
import com.atlas.promo.event.EventCalendar;
import com.atlas.promo.event.SeasonEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The calendar rules without Spring: event window, door days, double-beans days, seasons and time zone. */
class EventCalendarTest {

    private final TestClock clock = new TestClock();
    private PromoProperties properties;
    private EventCalendar calendar;
    private Event christmas;

    @BeforeEach
    void setUp() {
        christmas = new Event();
        christmas.setCode("XMAS");
        christmas.setTheme("christmas");
        christmas.setSeason("CHRISTMAS");
        christmas.setStart("2026-12-14");
        christmas.setEnd("2026-12-25");
        christmas.setDoubleBeans(new ArrayList<>(List.of("2026-12-24", "2026-12-25")));
        List<Door> doors = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            Door door = new Door();
            door.setBeans(10);
            doors.add(door);
        }
        christmas.setDoors(doors);
        properties = new PromoProperties();
        properties.getEvents().put("christmas", christmas);
        calendar = new EventCalendar(properties, clock);
    }

    @Test
    void runsFromTheFirstToTheLastDayInclusive() {
        clock.at("2026-12-13T23:59");
        assertThat(calendar.active()).isEmpty();
        clock.at("2026-12-14T00:00");
        assertThat(calendar.active()).map(e -> e.dayOf(calendar.today())).contains(1);
        clock.at("2026-12-25T23:59");
        assertThat(calendar.active()).map(e -> e.dayOf(calendar.today())).contains(12);
        clock.at("2026-12-26T00:00");
        assertThat(calendar.active()).isEmpty();
    }

    @Test
    void daysFollowTheStoresTimeZone() {
        // 16:30 UTC on Dec 13 is 00:30 on Dec 14 in Shanghai: day 1 has begun.
        clock.at("2026-12-14T00:30");
        assertThat(calendar.today()).isEqualTo(LocalDate.of(2026, 12, 14));
        assertThat(calendar.active()).isPresent();
    }

    @Test
    void doubleBeansOnlyOnItsDays() {
        clock.at("2026-12-23T12:00");
        assertThat(calendar.boostToday()).isEqualTo(100);
        clock.at("2026-12-24T12:00");
        assertThat(calendar.boostToday()).isEqualTo(200);
        clock.at("2026-12-27T12:00");
        assertThat(calendar.boostToday()).isEqualTo(100);
    }

    @Test
    void theSeasonalMenuFollowsTheEvent() {
        clock.at("2026-12-20T12:00");
        assertThat(calendar.activeSeasons()).containsExactly("CHRISTMAS");
        christmas.setEnabled(false); // switched off in Nacos
        assertThat(calendar.activeSeasons()).isEmpty();
        assertThat(calendar.active()).isEmpty();
        assertThat(calendar.boostToday()).isEqualTo(100);
    }

    @Test
    void movingTheDatesMovesTheDoors() {
        // A demo in January: the event is moved in Nacos, door 3 is today.
        christmas.setStart("2027-01-08");
        christmas.setEnd("2027-01-19");
        clock.at("2027-01-10T09:00");
        SeasonEvent event = calendar.active().orElseThrow();
        assertThat(event.dayOf(calendar.today())).isEqualTo(3);
        assertThat(event.doorCount()).isEqualTo(12);
    }

    @Test
    void anInvalidEventIsIgnoredNotFatal() {
        christmas.setEnd("25 December");
        clock.at("2026-12-20T12:00");
        assertThat(calendar.active()).isEmpty();
        christmas.setEnd("2026-12-10"); // ends before it starts
        assertThat(calendar.active()).isEmpty();
    }
}
