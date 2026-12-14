package com.atlas.assistant.chat;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** One earlier message of the conversation, sent back by the front end (the service keeps no chat state). */
public record ChatTurn(@NotBlank @Pattern(regexp = "user|assistant") String role,
                       @NotBlank @Size(max = 2000) String text) {
}
