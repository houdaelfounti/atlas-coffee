package com.atlas.assistant.chat;

import java.util.List;

/**
 * @param mode     "AI" (language model) or "RULES" (built-in answers)
 * @param degraded true when the model should have answered but could not (error or circuit open)
 */
public record ChatReply(String reply, String mode, String provider, boolean degraded,
                        List<SuggestionVO> suggestions, List<ChatActionVO> actions) {

    public static final String AI = "AI";
    public static final String RULES = "RULES";
}
