package com.atlas.assistant.chat;

import com.atlas.assistant.recommend.Recommender;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static com.atlas.assistant.Fixtures.*;
import static org.assertj.core.api.Assertions.assertThat;

class RuleAssistantTest {

    private final RuleAssistant rules = new RuleAssistant(new Recommender());
    private final CustomerContext ctx = context(List.of(order("2129800000000482706", "PREPARING", LATTE, 1, Map.of())), List.of());

    @Test
    void suggestsThreeOrderableItemsInBothLanguages() {
        ChatReply en = rules.answer("Can you recommend something?", "en", ctx, false, null);
        ChatReply zh = rules.answer("推荐一杯饮品", "zh", ctx, false, null);

        assertThat(en.mode()).isEqualTo(ChatReply.RULES);
        assertThat(en.suggestions()).hasSize(3);
        assertThat(zh.suggestions()).hasSize(3);
        assertThat(zh.reply()).contains("推荐");
    }

    @Test
    void aWishNarrowsTheSuggestions() {
        ChatReply tea = rules.answer("I'd like some tea", "en", ctx, false, null);
        ChatReply food = rules.answer("我饿了，有什么吃的", "zh", ctx, false, null);

        assertThat(tea.suggestions()).extracting(SuggestionVO::drinkId).containsExactly(MATCHA);
        assertThat(food.suggestions()).extracting(SuggestionVO::drinkId).containsExactly(CROISSANT);
    }

    @Test
    void answersWhereTheOrderIsWithoutThePickupCode() {
        ChatReply en = rules.answer("Where is my order?", "en", ctx, false, null);
        ChatReply zh = rules.answer("我的订单好了吗", "zh", ctx, false, null);

        assertThat(en.reply()).contains("#482706").contains("making").contains("3 min");
        assertThat(zh.reply()).contains("#482706").contains("制作");
    }

    @Test
    void humansAndRefundsLeadToTheSupportForm() {
        ChatReply human = rules.answer("I want to talk to a human, my drink was wrong", "en", ctx, false, null);
        ChatReply refund = rules.answer("怎么退款", "zh", ctx, false, null);

        assertThat(human.actions()).singleElement().satisfies(a -> {
            assertThat(a.type()).isEqualTo(ChatActionVO.SUPPORT);
            assertThat(a.orderNo()).isEqualTo("2129800000000482706");
            assertThat(a.draft()).contains("my drink was wrong");
        });
        assertThat(refund.reply()).contains("退款");
        assertThat(refund.actions()).hasSize(1);
    }

    @Test
    void knowsTheHoursAndTheItems() {
        assertThat(rules.answer("What time do you close?", "en", ctx, false, null).reply()).contains("08:00 to 22:00");
        assertThat(rules.answer("营业时间", "zh", ctx, false, null).reply()).contains("08:00–22:00");
        ChatReply latte = rules.answer("tell me about the coconut latte", "en", ctx, false, null);
        assertThat(latte.reply()).startsWith("Coconut Latte");
        assertThat(latte.suggestions()).extracting(SuggestionVO::drinkId).containsExactly(COCONUT_LATTE);
    }

    @Test
    void saysWhenOrdersCannotBeChecked() {
        CustomerContext noOrders = new CustomerContext(1L, menu(), List.of(), false, List.of(), null);

        assertThat(rules.answer("where is my order", "en", noOrders, false, null).reply()).contains("can't reach");
    }
}
