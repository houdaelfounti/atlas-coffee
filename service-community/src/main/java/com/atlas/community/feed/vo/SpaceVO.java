package com.atlas.community.feed.vo;

import com.atlas.common.dto.LocalizedText;

import java.time.LocalDateTime;
import java.util.List;

/**
 * A space with its numbers for one viewer. {@code offers} are service-promo offer codes and
 * {@code drinks} menu item ids: the front end shows them from the offers list and the menu it already has.
 */
public record SpaceVO(String key, LocalizedText name, LocalizedText tagline, LocalizedText description,
                      String color, List<String> offers, List<Long> drinks, long members, long posts,
                      boolean joined, LocalDateTime lastPostTime) {
}
