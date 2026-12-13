package com.atlas.assistant.chat;

import com.alibaba.csp.sentinel.Entry;
import com.alibaba.csp.sentinel.SphU;
import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.atlas.assistant.config.AssistantProperties;
import com.atlas.assistant.config.SentinelRules;
import com.atlas.assistant.llm.LlmAssistant;
import com.atlas.assistant.llm.LlmException;
import com.atlas.common.exception.BizException;
import com.atlas.common.result.ResultCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * One chat message: load the customer's context, answer with the language model when it is configured,
 * otherwise (or when it fails) with the rule-based assistant. The whole message is the Sentinel resource
 * "assistantChat" (flow rule): above the limit the customer is asked to try again.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ChatService {

    private final ContextLoader contextLoader;
    private final LlmAssistant llmAssistant;
    private final RuleAssistant ruleAssistant;
    private final AssistantProperties properties;

    public ChatReply chat(Long userId, ChatRequest request) {
        try (Entry ignored = SphU.entry(SentinelRules.CHAT)) {
            CustomerContext ctx = contextLoader.load(userId);
            AssistantProperties.Llm llm = properties.getLlm();
            if (!llm.isUsable()) {
                return ruleAssistant.answer(request.message(), request.language(), ctx, false, null);
            }
            try {
                return llmAssistant.answer(request, ctx);
            } catch (LlmException e) {
                log.warn("{} could not answer ({}); answering with rules", llm.getProvider(), e.getMessage());
            } catch (RuntimeException e) {
                log.error("{} answer failed; answering with rules", llm.getProvider(), e);
            }
            return ruleAssistant.answer(request.message(), request.language(), ctx, true, llm.getProvider());
        } catch (BlockException e) {
            log.warn("assistantChat blocked by Sentinel flow rule");
            throw new BizException(ResultCode.TOO_MANY_REQUESTS, "The assistant is busy, please try again in a moment");
        }
    }

    public AssistantInfoVO info() {
        AssistantProperties.Llm llm = properties.getLlm();
        return llm.isUsable()
                ? new AssistantInfoVO(ChatReply.AI, llm.getProvider(), llm.getModel())
                : new AssistantInfoVO(ChatReply.RULES, null, null);
    }
}
