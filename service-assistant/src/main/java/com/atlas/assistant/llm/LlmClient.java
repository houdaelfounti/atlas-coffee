package com.atlas.assistant.llm;

import java.util.List;
import java.util.Map;

/** A chat-completions call in the OpenAI message format (which Qwen, DeepSeek and others accept). */
public interface LlmClient {

    /** @param tools function definitions the model may call; empty means it must answer in text */
    LlmReply complete(List<Map<String, Object>> messages, List<Map<String, Object>> tools);
}
