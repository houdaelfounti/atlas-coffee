package com.atlas.assistant.llm;

import java.util.List;
import java.util.Map;

/**
 * One answer of the model: either text, or tool calls to run before it answers.
 *
 * @param assistantMessage the model's message as it must be sent back in the next request (with its tool calls)
 */
public record LlmReply(String content, List<ToolCall> toolCalls, Map<String, Object> assistantMessage) {

    public record ToolCall(String id, String name, String arguments) {
    }
}
