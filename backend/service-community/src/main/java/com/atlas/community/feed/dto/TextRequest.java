package com.atlas.community.feed.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** A comment. */
public record TextRequest(@NotBlank @Size(max = 1000) String text) {
}
