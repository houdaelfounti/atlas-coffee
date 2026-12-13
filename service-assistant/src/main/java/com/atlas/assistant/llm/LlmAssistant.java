package com.atlas.assistant.llm;

import com.alibaba.csp.sentinel.Entry;
import com.alibaba.csp.sentinel.SphU;
import com.alibaba.csp.sentinel.Tracer;
import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.atlas.assistant.chat.ChatActionVO;
import com.atlas.assistant.chat.ChatReply;
import com.atlas.assistant.chat.ChatRequest;
import com.atlas.assistant.chat.ChatTurn;
import com.atlas.assistant.chat.CustomerContext;
import com.atlas.assistant.chat.SuggestionVO;
import com.atlas.assistant.config.AssistantProperties;
import com.atlas.assistant.config.SentinelRules;
import com.atlas.assistant.recommend.Recommender;
import com.atlas.common.dto.CatalogItemDTO;
import com.atlas.common.dto.LocalizedText;
import com.atlas.common.dto.OrderHistoryDTO;
import com.atlas.common.dto.PricedOption;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * The assistant with a language model. The model never sees the databases: it asks for facts through
 * tools that read the live context (menu, the customer's orders, hours, recommendations), and it can only
 * show drink cards and offer the support form. Cards are built from service-menu data, so a name or price
 * the model gets wrong never reaches the customer as a card. Every model call goes through the Sentinel
 * resource "assistantLlm" (circuit breaker); any failure ends in {@link LlmException} and the caller falls
 * back to the rule-based assistant.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LlmAssistant {

    private static final int MAX_CARDS = 3;
    private static final int MAX_HISTORY_TURNS = 10;
    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final LlmClient client;
    private final AssistantProperties properties;
    private final Recommender recommender;
    private final ObjectMapper objectMapper;

    public ChatReply answer(ChatRequest request, CustomerContext ctx) {
        String lang = request.language();
        List<Map<String, Object>> messages = new ArrayList<>();
        messages.add(message("system", systemPrompt(lang)));
        List<ChatTurn> turns = request.turns();
        for (ChatTurn turn : turns.subList(Math.max(0, turns.size() - MAX_HISTORY_TURNS), turns.size())) {
            messages.add(message(turn.role(), turn.text()));
        }
        messages.add(message("user", request.message()));

        Tools tools = new Tools(ctx, lang, request.message());
        int rounds = properties.getLlm().getMaxToolRounds();
        int toolCalls = 0;
        for (int round = 0; round <= rounds; round++) {
            // The last round offers no tools, so the model has to answer in text.
            LlmReply reply = guardedCall(messages, round < rounds ? TOOL_DEFINITIONS : List.of());
            if (reply.toolCalls().isEmpty()) {
                String text = reply.content() == null ? "" : reply.content().trim();
                if (text.isEmpty()) {
                    throw new LlmException("empty answer");
                }
                log.info("Chat for user {} answered by {} after {} tool call(s), {} card(s)",
                        ctx.userId(), properties.getLlm().getProvider(), toolCalls, tools.cards.size());
                return new ChatReply(text, ChatReply.AI, properties.getLlm().getProvider(), false,
                        List.copyOf(tools.cards.values()), List.copyOf(tools.actions));
            }
            messages.add(reply.assistantMessage());
            for (LlmReply.ToolCall call : reply.toolCalls()) {
                toolCalls++;
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("role", "tool");
                result.put("tool_call_id", call.id());
                result.put("content", tools.run(call.name(), call.arguments()));
                messages.add(result);
            }
        }
        throw new LlmException("no answer after " + rounds + " tool rounds");
    }

    /** One model call inside the Sentinel resource: failures feed the circuit breaker, an open circuit skips the call. */
    private LlmReply guardedCall(List<Map<String, Object>> messages, List<Map<String, Object>> tools) {
        Entry entry = null;
        try {
            entry = SphU.entry(SentinelRules.LLM);
            return client.complete(messages, tools);
        } catch (BlockException e) {
            throw new LlmException("circuit breaker OPEN, model call skipped", e);
        } catch (RuntimeException e) {
            Tracer.traceEntry(e, entry);
            throw e instanceof LlmException ? e : new LlmException(e.getMessage(), e);
        } finally {
            if (entry != null) {
                entry.exit();
            }
        }
    }

    private String systemPrompt(String lang) {
        String now = ZonedDateTime.now(ZoneId.of("Asia/Shanghai")).format(WHEN);
        return """
                You are the in-app assistant of Atlas Coffee (阿特拉斯咖啡), a coffee shop where customers order \
                ahead in the app and pick up at the counter with a 4-digit code.
                Reply in %s. Keep it short: at most 3 sentences unless the customer asks for more. No markdown.
                It is %s in Shanghai.
                Only help with Atlas Coffee: drinks and food, the customer's orders, opening hours, payment, \
                pickup and refunds. Politely decline anything else.
                Use the tools for every fact. Never invent items, prices, discounts, waiting times or order states.
                To suggest something, call get_recommendations (or get_menu for a specific wish), then call \
                show_items with at most 3 items: the app shows them as cards with the real price. Mention them \
                briefly in your reply.
                You cannot place, pay, cancel or refund orders. Explain what the customer can do in the app: \
                an unpaid order can be cancelled any time; a paid order can be cancelled for a full refund from \
                its order page until the barista starts making it.
                If the customer wants a person, complains, reports a problem, or needs something you cannot do, \
                call offer_support with a one-line summary, and tell them the form is below.
                Never ask for or reveal passwords, payment details or pickup codes.
                """.formatted("zh".equals(lang) ? "Simplified Chinese" : "English", now);
    }

    private static Map<String, Object> message(String role, String content) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("role", role);
        m.put("content", content);
        return m;
    }

    // ---------------------------------------------------------------- tools

    private static final List<Map<String, Object>> TOOL_DEFINITIONS = List.of(
            tool("get_menu", "The current menu: every item with id, names, category, base price, tags and whether"
                            + " it can be ordered now. Optionally only one category.",
                    Map.of("category", Map.of("type", "string",
                            "enum", List.of("SIGNATURE", "COFFEE", "FRUIT", "TEA", "NON_COFFEE", "BAKERY"))),
                    List.of()),
            tool("get_recommendations", "Up to 3 picks for this customer from their order history, this week's"
                    + " popular items and new items, each with a reason.", Map.of(), List.of()),
            tool("get_my_orders", "The customer's latest orders: status, items, total, and for orders waiting at"
                    + " the bar the orders ahead and the estimated wait in minutes.", Map.of(), List.of()),
            tool("get_store_info", "Opening hours, whether the store is open now, and the ordering rules.",
                    Map.of(), List.of()),
            tool("show_items", "Show drink or food cards in the chat (max 3). Use item ids from get_menu or"
                            + " get_recommendations; give each a short reason in the customer's language.",
                    Map.of("items", Map.of("type", "array", "items", Map.of("type", "object",
                            "properties", Map.of("drink_id", Map.of("type", "integer"),
                                    "reason", Map.of("type", "string")),
                            "required", List.of("drink_id")))),
                    List.of("items")),
            tool("offer_support", "Offer the customer the form to contact staff, pre-filled. Nothing is sent until"
                            + " the customer presses Send.",
                    Map.of("summary", Map.of("type", "string", "description", "One line for the staff"),
                            "order_no", Map.of("type", "string", "description",
                                    "The order it is about, if any, e.g. #482706")),
                    List.of("summary")));

    private static Map<String, Object> tool(String name, String description, Map<String, Object> properties,
                                            List<String> required) {
        Map<String, Object> parameters = new LinkedHashMap<>();
        parameters.put("type", "object");
        parameters.put("properties", properties);
        parameters.put("required", required);
        return Map.of("type", "function", "function",
                Map.of("name", name, "description", description, "parameters", parameters));
    }

    /** The tools for one message: they read the context loaded for it and collect cards and actions. */
    private class Tools {

        private final CustomerContext ctx;
        private final String lang;
        private final String userMessage;
        private final Map<Long, SuggestionVO> cards = new LinkedHashMap<>();
        private final List<ChatActionVO> actions = new ArrayList<>();
        private final Map<Long, Map<String, String>> usualOptions = new LinkedHashMap<>();

        Tools(CustomerContext ctx, String lang, String userMessage) {
            this.ctx = ctx;
            this.lang = lang;
            this.userMessage = userMessage;
        }

        String run(String name, String arguments) {
            JsonNode args;
            try {
                args = objectMapper.readTree(arguments == null || arguments.isBlank() ? "{}" : arguments);
            } catch (JsonProcessingException e) {
                return json(Map.of("error", "arguments are not valid JSON"));
            }
            log.debug("Tool {} {}", name, arguments);
            return json(switch (name) {
                case "get_menu" -> menu(args.path("category").asText(null));
                case "get_recommendations" -> recommendations();
                case "get_my_orders" -> orders();
                case "get_store_info" -> store();
                case "show_items" -> showItems(args.path("items"));
                case "offer_support" -> offerSupport(args.path("summary").asText(""), args.path("order_no").asText(null));
                default -> Map.of("error", "unknown tool " + name);
            });
        }

        private Object menu(String category) {
            if (ctx.menu().isEmpty()) {
                return Map.of("error", "the menu is unavailable right now");
            }
            return ctx.menu().stream()
                    .filter(i -> category == null || category.equals(i.getCategory()))
                    .map(i -> {
                        Map<String, Object> m = new LinkedHashMap<>();
                        m.put("id", i.getId());
                        m.put("name", i.getName().getEn());
                        m.put("name_zh", i.getName().getZh());
                        m.put("category", i.getCategory());
                        m.put("price_yuan", i.getPrice());
                        m.put("tags", i.getTags());
                        m.put("can_order_now", CustomerContext.orderable(i));
                        m.put("options", i.getOptions());
                        return m;
                    }).toList();
        }

        private Object recommendations() {
            List<SuggestionVO> picks = recommender.recommend(ctx, MAX_CARDS);
            picks.forEach(p -> usualOptions.put(p.drinkId(), p.options()));
            return picks.stream().map(p -> Map.of(
                    "drink_id", p.drinkId(),
                    "name", text(p.name()),
                    "price_yuan", p.price(),
                    "reason", text(p.reason()))).toList();
        }

        private Object orders() {
            if (!ctx.ordersLoaded()) {
                return Map.of("error", "orders are unavailable right now");
            }
            return ctx.orders().stream().limit(5).map(o -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("order", "#" + shortNo(o.getOrderNo()));
                m.put("status", o.getStatus());
                m.put("placed", o.getCreateTime() == null ? null : o.getCreateTime().format(WHEN));
                m.put("total_yuan", o.getPayAmount());
                m.put("items", o.getItems().stream().map(this::line).toList());
                if (o.getWaitMinutes() != null) {
                    m.put("orders_ahead", o.getOrdersAhead());
                    m.put("wait_minutes", o.getWaitMinutes());
                }
                return m;
            }).toList();
        }

        private Object store() {
            Map<String, Object> m = new LinkedHashMap<>();
            if (ctx.store() != null) {
                m.put("hours", ctx.store().getHours() + " (Asia/Shanghai)");
                m.put("open_now", ctx.store().getOpenNow());
            } else {
                m.put("hours", "unavailable right now");
            }
            m.put("rules", List.of(
                    "Pay from the in-app wallet; unpaid orders are cancelled after 10 minutes.",
                    "A paid order can be cancelled for a full refund until the barista starts making it.",
                    "Pickup needs the 4-digit code shown on the order page.",
                    "At most 10 of one item and 20 items per order; one coupon per order."));
            return m;
        }

        private Object showItems(JsonNode items) {
            List<Long> shown = new ArrayList<>();
            List<Long> notAvailable = new ArrayList<>();
            for (JsonNode node : items) {
                long id = node.path("drink_id").asLong(-1);
                CatalogItemDTO item = ctx.item(id).filter(CustomerContext::orderable).orElse(null);
                if (item == null || cards.size() >= MAX_CARDS) {
                    notAvailable.add(id);
                    continue;
                }
                String reason = node.path("reason").asText("").trim();
                cards.putIfAbsent(id, new SuggestionVO(item.getId(), item.getName(), item.getImage(), item.getPrice(),
                        reason.isEmpty() ? null : new LocalizedText(reason, reason), usualOptions.get(id)));
                shown.add(id);
            }
            return Map.of("shown", shown, "not_available", notAvailable);
        }

        private Object offerSupport(String summary, String orderRef) {
            String orderNo = ctx.findOrder(orderRef).map(OrderHistoryDTO::getOrderNo)
                    .orElse(ctx.orders().isEmpty() ? null : ctx.orders().get(0).getOrderNo());
            String subject = summary.isBlank() ? userMessage : summary;
            if (subject.length() > 100) {
                subject = subject.substring(0, 97) + "...";
            }
            if (actions.isEmpty()) {
                actions.add(new ChatActionVO(ChatActionVO.SUPPORT, orderNo, subject, userMessage));
            }
            return Map.of("ok", true, "note", "The app now shows the customer a pre-filled form to send to staff.");
        }

        private String line(OrderHistoryDTO.Item item) {
            String options = item.getOptions() == null ? "" : item.getOptions().stream()
                    .map(PricedOption::getName).map(LlmAssistant.this::textEn).collect(Collectors.joining(", "));
            return item.getName().getEn() + (options.isEmpty() ? "" : " (" + options + ")") + " x" + item.getQuantity();
        }

        private String text(LocalizedText t) {
            return "zh".equals(lang) ? t.getZh() : t.getEn();
        }
    }

    private String textEn(LocalizedText t) {
        return t == null ? "" : t.getEn();
    }

    private String json(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            return "{\"error\":\"cannot encode the result\"}";
        }
    }

    private static String shortNo(String orderNo) {
        return orderNo.length() > 6 ? orderNo.substring(orderNo.length() - 6) : orderNo;
    }
}
