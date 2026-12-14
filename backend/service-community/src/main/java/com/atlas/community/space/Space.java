package com.atlas.community.space;

import com.atlas.common.dto.LocalizedText;

import java.util.List;

/** One coffee space as configured: what it is about, its colour, the offers and drinks it suggests. */
public record Space(String key, int sort, LocalizedText name, LocalizedText tagline, LocalizedText description,
                    String color, List<String> offers, List<Long> drinks) {
}
