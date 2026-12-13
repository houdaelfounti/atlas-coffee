package com.atlas.assistant.support.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** @param orderNo optional; must be one of the customer's own orders */
public record NewTicketRequest(@Size(max = 100) String subject,
                               @NotBlank @Size(max = 1000) String message,
                               @Size(max = 32) String orderNo) {
}
