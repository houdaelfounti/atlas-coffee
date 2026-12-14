package com.atlas.community.feed.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;

/** Text, a drink card, or both. The length limit is checked again from configuration. */
public record NewPostRequest(@Size(max = 2000) String text, @Valid DrinkPick drink) {
}
