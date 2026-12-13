package com.atlas.assistant.chat;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * @param history the last turns of the conversation, oldest first (at most 20)
 * @param lang    the customer's UI language, "en" or "zh": the assistant answers in it
 */
public record ChatRequest(@NotBlank @Size(max = 500) String message,
                          @Size(max = 20) List<@Valid ChatTurn> history,
                          @Pattern(regexp = "en|zh") String lang) {

    public String language() {
        return "zh".equals(lang) ? "zh" : "en";
    }

    public List<ChatTurn> turns() {
        return history == null ? List.of() : history;
    }
}
