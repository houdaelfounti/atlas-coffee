package com.atlas.community.feed.dto;

import jakarta.validation.constraints.Size;

/** @param reason SPAM, RUDE, OFF_TOPIC or OTHER (anything else counts as OTHER) */
public record ReportRequest(@Size(max = 20) String reason) {
}
