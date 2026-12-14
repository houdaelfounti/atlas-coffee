package com.atlas.assistant.support.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record TicketReplyRequest(@NotBlank @Size(max = 1000) String message) {
}
