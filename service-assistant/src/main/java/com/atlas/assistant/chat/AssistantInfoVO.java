package com.atlas.assistant.chat;

/** What the chat header shows: whether the language model is in use, and which one. */
public record AssistantInfoVO(String mode, String provider, String model) {
}
