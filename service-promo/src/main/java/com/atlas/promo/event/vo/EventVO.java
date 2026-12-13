package com.atlas.promo.event.vo;

import com.atlas.common.dto.LocalizedText;

import java.time.LocalDate;
import java.util.List;

/**
 * The event running today, for the front end: theme, banner texts, where we are in it and whether today
 * is a double-beans day. {@code boostPercent} is today's boost (100 on an ordinary event day).
 */
public record EventVO(String code, String theme, String season, LocalizedText name, LocalizedText tagline,
                      LocalDate start, LocalDate end, LocalDate today, int day, int days, int daysLeft,
                      int doors, boolean doubleBeansToday, int boostPercent, List<LocalDate> doubleBeansDays) {
}
