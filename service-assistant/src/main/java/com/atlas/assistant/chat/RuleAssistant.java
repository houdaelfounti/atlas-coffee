package com.atlas.assistant.chat;

import com.atlas.assistant.recommend.Recommender;
import com.atlas.common.dto.CatalogItemDTO;
import com.atlas.common.dto.LocalizedText;
import com.atlas.common.dto.OrderHistoryDTO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * The assistant without a language model: keyword intents in English and Chinese, answered from the
 * same live data (menu, orders, hours) and the same recommender. Used when no model is configured, and as
 * the fallback when the model fails or its circuit breaker is open. Predictable, free, always available.
 */
@Component
@RequiredArgsConstructor
public class RuleAssistant {

    private static final List<String> SUPPORT = List.of("support", "human", "person", "staff", "agent", "complain",
            "complaint", "problem", "wrong", "missing", "客服", "人工", "投诉", "问题", "不对", "错了", "联系");
    private static final List<String> STATUS = List.of("my order", "order status", "where is", "ready yet", "how long",
            "wait", "progress", "订单", "进度", "好了吗", "多久", "做好");
    private static final List<String> REFUND = List.of("refund", "cancel", "money back", "退款", "取消", "退钱");
    private static final List<String> HOURS = List.of("open", "close", "hours", "opening", "营业", "几点", "开门", "关门");
    private static final List<String> RECOMMEND = List.of("recommend", "suggest", "what should", "something", "try",
            "thirsty", "hungry", "drink", "推荐", "喝什么", "建议", "来一杯", "吃什么", "想喝");
    private static final List<String> GREETING = List.of("hi", "hello", "hey", "good morning", "你好", "嗨", "您好");

    private final Recommender recommender;

    public ChatReply answer(String message, String lang, CustomerContext ctx, boolean degraded, String provider) {
        Answer a = route(message.toLowerCase(Locale.ROOT), message, lang, ctx);
        return new ChatReply(a.text(), ChatReply.RULES, provider, degraded, a.suggestions(), a.actions());
    }

    private Answer route(String msg, String original, String lang, CustomerContext ctx) {
        if (containsAny(msg, SUPPORT)) {
            return support(original, lang, ctx);
        }
        if (containsAny(msg, REFUND)) {
            return refund(original, lang, ctx);
        }
        if (containsAny(msg, STATUS)) {
            return status(lang, ctx);
        }
        if (containsAny(msg, HOURS)) {
            return hours(lang, ctx);
        }
        Optional<CatalogItemDTO> item = mentionedItem(msg, ctx);
        if (item.isPresent() && !containsAny(msg, RECOMMEND)) {
            return describe(item.get(), lang);
        }
        if (containsAny(msg, RECOMMEND) || categoryFilter(msg) != null) {
            return recommend(msg, lang, ctx);
        }
        if (isGreeting(msg)) {
            return Answer.text(t(lang, "Hi! I can suggest a drink, check on your order, tell you our opening hours,"
                    + " or put you in touch with our staff.", "你好！我可以为你推荐饮品、查询订单进度、告诉你营业时间，"
                    + "或者帮你联系门店工作人员。"));
        }
        return Answer.text(t(lang, "Sorry, I didn't quite get that. Try \"suggest a drink\", \"where is my order\","
                + " \"opening hours\", or \"talk to staff\".", "抱歉，我没太明白。可以试试：“推荐一杯”、“我的订单好了吗”、"
                + "“营业时间”或“联系客服”。"));
    }

    // ---------------------------------------------------------------- intents

    private Answer recommend(String msg, String lang, CustomerContext ctx) {
        if (ctx.menu().isEmpty()) {
            return Answer.text(t(lang, "I can't see the menu right now, please try again in a moment.",
                    "暂时无法获取菜单，请稍后再试。"));
        }
        Predicate<CatalogItemDTO> filter = categoryFilter(msg);
        List<SuggestionVO> picks = recommender.recommend(ctx, 3, filter == null ? i -> true : filter);
        if (picks.isEmpty()) {
            return Answer.text(t(lang, "Nothing matching is available right now. Here is the whole menu instead.",
                    "暂时没有符合的饮品，可以看看完整菜单。"));
        }
        String intro = ctx.orders().isEmpty()
                ? t(lang, "Here are a few favourites to start with:", "先试试这几款人气饮品：")
                : t(lang, "Picked for you, from what you like and what's popular:", "根据你的口味和本周热门，为你推荐：");
        return new Answer(intro, picks, List.of());
    }

    private Answer status(String lang, CustomerContext ctx) {
        Optional<OrderHistoryDTO> active = ctx.orders().stream()
                .filter(o -> List.of("CREATED", "PAID", "PREPARING", "READY").contains(o.getStatus()))
                .findFirst();
        if (active.isEmpty()) {
            return Answer.text(!ctx.ordersLoaded()
                    ? t(lang, "I can't reach the order service right now, please check My orders.",
                    "暂时无法查询订单，请在“我的订单”中查看。")
                    : t(lang, "You have no open orders right now.", "你目前没有进行中的订单。"));
        }
        OrderHistoryDTO o = active.get();
        String no = "#" + shortNo(o.getOrderNo());
        String text = switch (o.getStatus()) {
            case "CREATED" -> t(lang, "Order " + no + " is waiting for payment (¥" + o.getPayAmount()
                            + "). Unpaid orders are cancelled after 10 minutes.",
                    "订单 " + no + " 待支付（¥" + o.getPayAmount() + "），10 分钟内未支付将自动取消。");
            case "PAID" -> t(lang, "Order " + no + " is paid and in the queue: " + ahead(o, lang)
                            + " Ready in about " + o.getWaitMinutes() + " min.",
                    "订单 " + no + " 已支付，正在排队：" + ahead(o, lang) + "预计约 " + o.getWaitMinutes() + " 分钟后可取。");
            case "PREPARING" -> t(lang, "The barista is making order " + no + " now, ready in about "
                            + o.getWaitMinutes() + " min.",
                    "咖啡师正在制作订单 " + no + "，预计约 " + o.getWaitMinutes() + " 分钟后可取。");
            default -> t(lang, "Order " + no + " is ready! Show your pickup code at the counter (it's on the order page).",
                    "订单 " + no + " 已做好！请到柜台出示取餐码（在订单页面上）。");
        };
        return Answer.text(text);
    }

    private Answer refund(String original, String lang, CustomerContext ctx) {
        String text = t(lang, "You can cancel an unpaid order at any time. A paid order can be cancelled for a full"
                        + " refund (money, coupon and stock) from its order page until the barista starts making it."
                        + " After that, our staff can help.",
                "未支付的订单可随时取消。已支付的订单在咖啡师开始制作前，可在订单页面取消并全额退款（含优惠券）。"
                        + "开始制作后，可以联系工作人员处理。");
        return new Answer(text, List.of(), List.of(supportAction(original, lang, ctx)));
    }

    private Answer support(String original, String lang, CustomerContext ctx) {
        return new Answer(t(lang, "I'll pass this to our staff. Check the details below and press Send; they'll"
                        + " reply in the Support tab.", "我会把你的问题转给门店工作人员。确认下面的内容后点击发送，"
                        + "回复会显示在“客服”标签页中。"),
                List.of(), List.of(supportAction(original, lang, ctx)));
    }

    private Answer hours(String lang, CustomerContext ctx) {
        if (ctx.store() == null) {
            return Answer.text(t(lang, "I can't check the opening hours right now.", "暂时无法查询营业时间。"));
        }
        boolean open = Boolean.TRUE.equals(ctx.store().getOpenNow());
        return Answer.text(t(lang, "We're open " + ctx.store().getHours() + " (Shanghai time), and we're "
                        + (open ? "open now." : "closed right now."),
                "营业时间 " + ctx.store().getHours().replace(" to ", "–") + "（北京时间），现在"
                        + (open ? "正在营业。" : "已打烊。")));
    }

    private Answer describe(CatalogItemDTO item, String lang) {
        String name = "zh".equals(lang) ? item.getName().getZh() : item.getName().getEn();
        String desc = item.getDescription() == null ? "" : ("zh".equals(lang) ? item.getDescription().getZh()
                : item.getDescription().getEn());
        String availability;
        if (!Boolean.TRUE.equals(item.getOnSale())) {
            availability = t(lang, "It's not on sale at the moment.", "目前暂停供应。");
        } else if (item.getStock() == null || item.getStock() <= 0) {
            availability = t(lang, "It's sold out right now.", "目前已售罄。");
        } else {
            availability = t(lang, "From ¥" + item.getPrice() + ".", "¥" + item.getPrice() + " 起。");
        }
        List<SuggestionVO> card = CustomerContext.orderable(item)
                ? List.of(new SuggestionVO(item.getId(), item.getName(), item.getImage(), item.getPrice(),
                new LocalizedText("You asked about it", "你问到的饮品"), null))
                : List.of();
        return new Answer(name + ": " + desc + (desc.isEmpty() ? "" : " ") + availability, card, List.of());
    }

    // ---------------------------------------------------------------- helpers

    private static ChatActionVO supportAction(String original, String lang, CustomerContext ctx) {
        String orderNo = ctx.orders().isEmpty() ? null : ctx.orders().get(0).getOrderNo();
        String subject = original.length() > 60 ? original.substring(0, 57) + "..." : original;
        return new ChatActionVO(ChatActionVO.SUPPORT, orderNo, subject, original);
    }

    /** The longest item name the message mentions ("coconut latte" wins over "latte"). */
    private static Optional<CatalogItemDTO> mentionedItem(String msg, CustomerContext ctx) {
        return ctx.menu().stream()
                .filter(i -> msg.contains(i.getName().getEn().toLowerCase(Locale.ROOT)) || msg.contains(i.getName().getZh()))
                .max(Comparator.comparingInt(i -> i.getName().getEn().length()));
    }

    /** A wish the menu can answer: a category, or "iced" / "hot". Null when the message names none. */
    static Predicate<CatalogItemDTO> categoryFilter(String msg) {
        if (containsAny(msg, List.of("tea", "matcha", "茶", "抹茶"))) {
            return i -> "TEA".equals(i.getCategory());
        }
        if (containsAny(msg, List.of("no coffee", "without coffee", "non-coffee", "caffeine", "不含咖啡", "不要咖啡", "无咖啡"))) {
            return i -> "NON_COFFEE".equals(i.getCategory()) || "TEA".equals(i.getCategory());
        }
        if (containsAny(msg, List.of("fruit", "fruity", "果"))) {
            return i -> "FRUIT".equals(i.getCategory());
        }
        if (containsAny(msg, List.of("eat", "food", "hungry", "snack", "bakery", "pastry", "吃", "面包", "点心", "饿"))) {
            return i -> "BAKERY".equals(i.getCategory());
        }
        if (containsAny(msg, List.of("iced", "cold", "cool", "冰", "凉"))) {
            return i -> i.getOptions() != null && i.getOptions().getOrDefault("TEMP", List.of()).contains("ICED");
        }
        if (containsAny(msg, List.of("hot", "warm", "热"))) {
            return i -> i.getOptions() != null && i.getOptions().getOrDefault("TEMP", List.of()).contains("HOT");
        }
        return null;
    }

    private static String ahead(OrderHistoryDTO o, String lang) {
        int n = o.getOrdersAhead() == null ? 0 : o.getOrdersAhead();
        if (n == 0) {
            return t(lang, "you're next.", "下一单就是你的，");
        }
        return t(lang, n + (n == 1 ? " order" : " orders") + " ahead of you.", "前面还有 " + n + " 单，");
    }

    private static boolean isGreeting(String msg) {
        String trimmed = msg.replaceAll("[!.?！。？~\\s]", "");
        return GREETING.stream().anyMatch(g -> trimmed.equals(g.replace(" ", "")) || msg.startsWith(g + " "));
    }

    private static boolean containsAny(String msg, List<String> words) {
        return words.stream().anyMatch(msg::contains);
    }

    static String shortNo(String orderNo) {
        return orderNo.length() > 6 ? orderNo.substring(orderNo.length() - 6) : orderNo;
    }

    private static String t(String lang, String en, String zh) {
        return "zh".equals(lang) ? zh : en;
    }

    private record Answer(String text, List<SuggestionVO> suggestions, List<ChatActionVO> actions) {
        static Answer text(String text) {
            return new Answer(text, List.of(), List.of());
        }
    }
}
