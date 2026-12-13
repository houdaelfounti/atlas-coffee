package com.atlas.promo.event;

import com.atlas.common.dto.LocalizedText;
import com.atlas.promo.config.PromoProperties;
import com.atlas.promo.config.PromoProperties.Event;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.context.scope.refresh.RefreshScopeRefreshedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

/**
 * Which event runs today, read fresh from the configuration on every call, so an edit published in Nacos
 * applies to the next request without a restart. Everything time-related goes through the injected Clock
 * and the store's time zone: Dec 24 starts at midnight in Shanghai, not on the server's clock.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class EventCalendar {

    private final PromoProperties properties;
    private final Clock clock;

    private String lastSummary;
    /** Last configuration problem logged, so an invalid event is reported once, not on every request. */
    private volatile String lastProblem;

    public LocalDate today() {
        return LocalDate.ofInstant(clock.instant(), ZoneId.of(properties.getZone()));
    }

    /** All valid, enabled events, earliest first. */
    public List<SeasonEvent> events() {
        List<SeasonEvent> result = new ArrayList<>();
        for (Map.Entry<String, Event> entry : properties.getEvents().entrySet()) {
            if (entry.getValue().isEnabled()) {
                parse(entry.getKey(), entry.getValue()).ifPresent(result::add);
            }
        }
        result.sort(Comparator.comparing(SeasonEvent::start));
        return result;
    }

    /** The event running on this date; when two overlap, the one that started first. */
    public Optional<SeasonEvent> activeOn(LocalDate date) {
        return events().stream().filter(e -> e.runsOn(date)).findFirst();
    }

    public Optional<SeasonEvent> active() {
        return activeOn(today());
    }

    /** Menu seasons on sale today (BR-18), e.g. [CHRISTMAS]. */
    public Set<String> activeSeasons() {
        LocalDate today = today();
        Set<String> seasons = new TreeSet<>();
        events().stream()
                .filter(e -> e.runsOn(today) && StringUtils.hasText(e.season()))
                .forEach(e -> seasons.add(e.season()));
        return seasons;
    }

    /** Bean boost for an order paid now (BR-19): the highest of the running events, 100 when none. */
    public int boostToday() {
        LocalDate today = today();
        return events().stream().mapToInt(e -> e.boostOn(today)).max().orElse(100);
    }

    // ---------------------------------------------------------------- demo evidence

    @PostConstruct
    public void init() {
        lastSummary = summary();
        log.info("Event calendar: {}", lastSummary);
    }

    /** One log line when a Nacos Config change actually changes the calendar. */
    @EventListener(RefreshScopeRefreshedEvent.class)
    public synchronized void onConfigRefresh() {
        String summary = summary();
        if (!summary.equals(lastSummary)) {
            log.info("Events changed from Nacos Config: {} -> {}", lastSummary, summary);
            lastSummary = summary;
        }
    }

    private String summary() {
        List<SeasonEvent> events = events();
        if (events.isEmpty()) {
            return "no events";
        }
        LocalDate today = today();
        List<String> parts = new ArrayList<>();
        for (SeasonEvent e : events) {
            parts.add(e.code() + " " + e.start() + ".." + e.end() + (e.runsOn(today) ? " (running, day "
                    + e.dayOf(today) + ")" : "") + (e.doubleBeans().isEmpty() ? "" : ", double beans "
                    + new TreeSet<>(e.doubleBeans())));
        }
        return String.join("; ", parts);
    }

    // ---------------------------------------------------------------- parsing

    private Optional<SeasonEvent> parse(String key, Event e) {
        try {
            LocalDate start = LocalDate.parse(e.getStart().trim());
            LocalDate end = LocalDate.parse(e.getEnd().trim());
            if (end.isBefore(start)) {
                return problem("Event " + key + " ignored: it ends (" + end + ") before it starts (" + start + ")");
            }
            Set<LocalDate> doubleBeans = new LinkedHashSet<>();
            for (String day : e.getDoubleBeans()) {
                doubleBeans.add(LocalDate.parse(day.trim()));
            }
            int boost = Math.max(100, Math.min(e.getBoostPercent(), 500));
            String code = StringUtils.hasText(e.getCode()) ? e.getCode() : key.toUpperCase();
            return Optional.of(new SeasonEvent(key, code, e.getTheme(), e.getSeason(),
                    new LocalizedText(e.getNameEn(), e.getNameZh()),
                    new LocalizedText(e.getTaglineEn(), e.getTaglineZh()),
                    start, end, Set.copyOf(doubleBeans), boost, List.copyOf(e.getDoors())));
        } catch (DateTimeParseException | NullPointerException ex) {
            return problem("Event " + key + " ignored: start, end and double-beans must be dates like 2026-12-24 ("
                    + ex.getMessage() + ")");
        }
    }

    private Optional<SeasonEvent> problem(String message) {
        if (!message.equals(lastProblem)) {
            lastProblem = message;
            log.error(message);
        }
        return Optional.empty();
    }
}
