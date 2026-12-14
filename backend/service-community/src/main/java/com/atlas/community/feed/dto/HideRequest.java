package com.atlas.community.feed.dto;

import jakarta.validation.constraints.Size;

/** Staff's optional note when hiding a post, shown to its author. */
public record HideRequest(@Size(max = 200) String note) {
}
