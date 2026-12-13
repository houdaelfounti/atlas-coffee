package com.atlas.assistant.llm;

import com.atlas.assistant.chat.ChatActionVO;
import com.atlas.assistant.chat.ChatReply;
import com.atlas.assistant.chat.ChatRequest;
import com.atlas.assistant.chat.ChatService;
import com.atlas.assistant.chat.ChatTurn;
import com.atlas.assistant.chat.ContextLoader;
import com.atlas.assistant.chat.CustomerContext;
import com.atlas.assistant.chat.RuleAssistant;
import com.atlas.assistant.chat.SuggestionVO;
import com.atlas.assistant.config.AssistantProperties;
import com.atlas.assistant.recommend.Recommender;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;

import static com.atlas.assistant.Fixtures.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * The model's side is scripted: each test says which tool calls the "model" makes and what it finally
 * writes. What is checked is ours: tools read the live context, cards only show real, orderable items
 * at the menu's price, and any model failure ends in the rule-based answer.
 */
class LlmAssistantTest {

    private final ObjectMapper json = new ObjectMapper();
    private final AssistantProperties properties = new AssistantProperties();
    private final ScriptedModel model = new ScriptedModel();
    private final LlmAssistant assistant = new LlmAssistant(model, properties, new Recommender(), json);
    private final CustomerContext ctx = context(List.of(order("2129800000000482706", "PAID", LATTE, 1, Map.of())), List.of());

    @BeforeEach
    void configure() {
        properties.getLlm().setApiKey("test-key");
    }

    @Test
    void toolsFeedTheModelAndCardsUseMenuData() {
        model.callTools(call("get_recommendations", "{}"), call("get_my_orders", "{}"));
        model.callTools(call("show_items", "{\"items\":[{\"drink_id\":" + MATCHA + ",\"reason\":\"Light and green\"},"
                + "{\"drink_id\":" + COLD_BREW + "},{\"drink_id\":999}]}"));
        model.answer("Try the Matcha Latte, it is only 1 yuan today!");

        ChatReply reply = assistant.answer(request("What should I drink?"), ctx);

        assertThat(reply.mode()).isEqualTo(ChatReply.AI);
        assertThat(reply.reply()).startsWith("Try the Matcha Latte");
        // Sold-out cold brew and unknown id 999 get no card; the card's price is the menu's, not the model's.
        assertThat(reply.suggestions()).singleElement().satisfies(card -> {
            assertThat(card.drinkId()).isEqualTo(MATCHA);
            assertThat(card.price()).isEqualByComparingTo(new BigDecimal("30"));
            assertThat(card.reason().getEn()).isEqualTo("Light and green");
        });
        // What the tools returned to the model: real data, no pickup code.
        String toolResults = model.requests.get(1).toString();
        assertThat(toolResults).contains("#482706").contains("PAID").contains("wait_minutes");
        assertThat(model.requests.get(2).toString()).contains("\"shown\":[" + MATCHA + "]").contains("999");
    }

    @Test
    void offerSupportPreparesTheFormButSendsNothing() {
        model.callTools(call("offer_support", "{\"summary\":\"Latte was cold\",\"order_no\":\"#482706\"}"));
        model.answer("Sorry about that! You can send this to our staff below.");

        ChatReply reply = assistant.answer(request("My latte was cold"), ctx);

        assertThat(reply.actions()).singleElement().satisfies(a -> {
            assertThat(a.type()).isEqualTo(ChatActionVO.SUPPORT);
            assertThat(a.orderNo()).isEqualTo("2129800000000482706");
            assertThat(a.subject()).isEqualTo("Latte was cold");
            assertThat(a.draft()).isEqualTo("My latte was cold");
        });
    }

    @Test
    void historyAndLanguageGoToTheModel() {
        model.answer("你好！");

        assistant.answer(new ChatRequest("你好", List.of(new ChatTurn("user", "hi"), new ChatTurn("assistant", "Hello!")), "zh"), ctx);

        String first = model.requests.get(0).toString();
        assertThat(first).contains("Reply in Simplified Chinese").contains("Hello!").contains("你好");
    }

    @Test
    void aModelThatNeverAnswersIsStopped() {
        for (int i = 0; i < 10; i++) {
            model.callTools(call("get_menu", "{}"));
        }

        assertThatThrownBy(() -> assistant.answer(request("menu please"), ctx)).isInstanceOf(LlmException.class);
        // 4 tool rounds, then one last request that offers no tools, so the model has to answer in text.
        assertThat(model.requests).hasSize(5);
        assertThat(model.toolsOfferedLastRound()).isFalse();
    }

    @Test
    void anyModelFailureFallsBackToRules() {
        model.fail(new LlmException("model answered HTTP 401: invalid api key"));
        ContextLoader loader = mock(ContextLoader.class);
        when(loader.load(1L)).thenReturn(ctx);
        ChatService service = new ChatService(loader, assistant, new RuleAssistant(new Recommender()), properties);

        ChatReply reply = service.chat(1L, request("recommend me something"));

        assertThat(reply.mode()).isEqualTo(ChatReply.RULES);
        assertThat(reply.degraded()).isTrue();
        assertThat(reply.suggestions()).hasSize(3);
    }

    @Test
    void withoutAKeyTheModelIsNeverCalled() {
        properties.getLlm().setApiKey("");
        ContextLoader loader = mock(ContextLoader.class);
        when(loader.load(1L)).thenReturn(ctx);
        ChatService service = new ChatService(loader, assistant, new RuleAssistant(new Recommender()), properties);

        ChatReply reply = service.chat(1L, request("hello"));

        assertThat(reply.mode()).isEqualTo(ChatReply.RULES);
        assertThat(reply.degraded()).isFalse();
        assertThat(model.requests).isEmpty();
    }

    // ---------------------------------------------------------------- helpers

    private static ChatRequest request(String message) {
        return new ChatRequest(message, List.of(), "en");
    }

    private static LlmReply.ToolCall call(String name, String arguments) {
        return new LlmReply.ToolCall("call-" + name, name, arguments);
    }

    /** A fake model: plays back scripted replies and records every request. */
    private static class ScriptedModel implements LlmClient {

        final List<List<Map<String, Object>>> requests = new ArrayList<>();
        private final LinkedList<Object> script = new LinkedList<>();
        private boolean lastHadTools = true;

        void callTools(LlmReply.ToolCall... calls) {
            script.add(List.of(calls));
        }

        void answer(String text) {
            script.add(text);
        }

        void fail(RuntimeException e) {
            script.add(e);
        }

        boolean toolsOfferedLastRound() {
            return lastHadTools;
        }

        @Override
        @SuppressWarnings("unchecked")
        public LlmReply complete(List<Map<String, Object>> messages, List<Map<String, Object>> tools) {
            requests.add(new ArrayList<>(messages));
            lastHadTools = !tools.isEmpty();
            Object next = script.isEmpty() ? "" : script.removeFirst();
            if (next instanceof RuntimeException e) {
                throw e;
            }
            if (next instanceof String text) {
                return new LlmReply(text, List.of(), Map.of("role", "assistant", "content", text));
            }
            List<LlmReply.ToolCall> calls = (List<LlmReply.ToolCall>) next;
            if (tools.isEmpty()) {
                return new LlmReply("", List.of(), Map.of("role", "assistant", "content", ""));
            }
            return new LlmReply(null, calls, Map.of("role", "assistant", "content", "", "tool_calls", calls.toString()));
        }
    }
}
