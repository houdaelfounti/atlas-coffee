package com.atlas.community.space;

import com.atlas.common.dto.LocalizedText;
import com.atlas.common.exception.BizException;
import com.atlas.common.result.ResultCode;
import com.atlas.community.config.CommunityProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.cloud.context.scope.refresh.RefreshScopeRefreshedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The spaces from atlas.community.spaces, read fresh on every call so a Nacos change applies at once.
 * A space that is switched off disappears (its posts stay in the database and come back with it);
 * a space without a name is logged once and left out, the others keep working.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SpaceCatalog {

    private static final Pattern COLOR = Pattern.compile("#[0-9a-fA-F]{6}");
    private static final String DEFAULT_COLOR = "#6f4428";

    private final CommunityProperties properties;
    private final Set<String> reported = new HashSet<>();
    private String described;

    public List<Space> spaces() {
        List<Space> result = new ArrayList<>();
        for (Map.Entry<String, CommunityProperties.Space> e : properties.getSpaces().entrySet()) {
            CommunityProperties.Space s = e.getValue();
            if (s == null || !s.isEnabled()) {
                continue;
            }
            if (isBlank(s.getNameEn())) {
                warnOnce(e.getKey(), "Space " + e.getKey() + " ignored: it needs name-en");
                continue;
            }
            String color = s.getColor() != null && COLOR.matcher(s.getColor()).matches() ? s.getColor() : DEFAULT_COLOR;
            result.add(new Space(e.getKey(), s.getSort(),
                    text(s.getNameEn(), s.getNameZh()),
                    text(s.getTaglineEn(), s.getTaglineZh()),
                    text(s.getDescriptionEn(), s.getDescriptionZh()),
                    color,
                    List.copyOf(s.getOffers() == null ? List.of() : s.getOffers()),
                    List.copyOf(s.getDrinks() == null ? List.of() : s.getDrinks())));
        }
        result.sort(Comparator.comparingInt(Space::sort).thenComparing(Space::key));
        return result;
    }

    /** An enabled space, or 404 (a switched-off space looks like a missing one). */
    public Space require(String key) {
        return spaces().stream().filter(s -> s.key().equals(key)).findFirst()
                .orElseThrow(() -> new BizException(ResultCode.NOT_FOUND, "Space not found"));
    }

    @EventListener(ApplicationReadyEvent.class)
    public void logAtStartup() {
        described = describe();
        log.info("Spaces: {}", described);
    }

    @EventListener(RefreshScopeRefreshedEvent.class)
    public synchronized void onConfigRefresh() {
        reported.clear();
        String now = describe();
        if (!now.equals(described)) {
            log.info("Spaces changed from Nacos Config: {} -> {}", described, now);
            described = now;
        }
    }

    private String describe() {
        List<String> parts = spaces().stream().map(s -> s.key() + " (" + s.name().getEn() + ")").toList();
        return parts.isEmpty() ? "none" : String.join(", ", parts);
    }

    private synchronized void warnOnce(String key, String message) {
        if (reported.add(key)) {
            log.error(message);
        }
    }

    private static LocalizedText text(String en, String zh) {
        String english = en == null ? "" : en.trim();
        return new LocalizedText(english, isBlank(zh) ? english : zh.trim());
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
