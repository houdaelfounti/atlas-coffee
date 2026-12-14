package com.atlas.promo.event;

import com.atlas.promo.event.vo.EventVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.TreeSet;
import java.util.ArrayList;

@Service
@RequiredArgsConstructor
public class EventService {

    private final EventCalendar calendar;

    /** The event running today, or null. */
    public EventVO current() {
        LocalDate today = calendar.today();
        return calendar.activeOn(today).map(e -> toVO(e, today)).orElse(null);
    }

    public EventVO toVO(SeasonEvent e, LocalDate today) {
        int boost = e.boostOn(today);
        return new EventVO(e.code(), e.theme(), e.season(), e.name(), e.tagline(), e.start(), e.end(), today,
                e.dayOf(today), e.days(), (int) ChronoUnit.DAYS.between(today, e.end()), e.doorCount(),
                boost > 100, boost, new ArrayList<>(new TreeSet<>(e.doubleBeans())));
    }
}
