package com.atlas.assistant.recommend;

import com.atlas.assistant.chat.SuggestionVO;
import com.atlas.common.dto.PopularItemDTO;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static com.atlas.assistant.Fixtures.*;
import static org.assertj.core.api.Assertions.assertThat;

class RecommenderTest {

    private final Recommender recommender = new Recommender();

    @Test
    void favouritesComeFirstWithTheUsualOptions() {
        var orders = List.of(
                order("A1", "PICKED_UP", AMERICANO, 2, Map.of("SIZE", "L", "MILK", "OAT")),
                order("A2", "PICKED_UP", AMERICANO, 1, Map.of("SIZE", "L", "MILK", "OAT")),
                order("A3", "PICKED_UP", AMERICANO, 1, Map.of("SIZE", "M", "MILK", "WHOLE")));

        List<SuggestionVO> picks = recommender.recommend(context(orders, List.of()), 3);

        SuggestionVO first = picks.get(0);
        assertThat(first.drinkId()).isEqualTo(AMERICANO);
        assertThat(first.reason().getEn()).isEqualTo("You've ordered it 4 times");
        assertThat(first.reason().getZh()).isEqualTo("你点过 4 次");
        assertThat(first.options()).containsEntry("SIZE", "L").containsEntry("MILK", "OAT");
        assertThat(picks).hasSize(3);
    }

    @Test
    void neverSuggestsWhatCannotBeOrdered() {
        var picks = recommender.recommend(context(List.of(), List.of(new PopularItemDTO(COLD_BREW, 50),
                new PopularItemDTO(MACCHIATO, 40))), 10);

        assertThat(picks).extracting(SuggestionVO::drinkId).doesNotContain(COLD_BREW, MACCHIATO);
    }

    @Test
    void newCustomersGetPopularBestSellerAndNewItems() {
        var picks = recommender.recommend(context(List.of(), List.of(new PopularItemDTO(MATCHA, 9))), 3);

        // Matcha 2.5 (most ordered this week), Latte 2 (best seller), Coconut Latte 1.5 (new)
        assertThat(picks).extracting(SuggestionVO::drinkId).containsExactly(MATCHA, LATTE, COCONUT_LATTE);
        assertThat(picks).extracting(p -> p.reason().getEn())
                .containsExactly("Popular this week", "Best seller", "New this season");
        assertThat(picks).allSatisfy(p -> assertThat(p.options()).isNull());
    }

    @Test
    void atMostTwoPicksRepeatTheHistory() {
        var orders = List.of(order("B1", "PICKED_UP",
                AMERICANO, 3, Map.of(), CAPPUCCINO, 2, Map.of(), MATCHA, 2, Map.of()));

        var picks = recommender.recommend(context(orders, List.of()), 3);

        long repeats = picks.stream().filter(p -> List.of(AMERICANO, CAPPUCCINO, MATCHA).contains(p.drinkId())).count();
        assertThat(repeats).isEqualTo(2);
    }

    @Test
    void cancelledAndRefundedOrdersDoNotCount() {
        var orders = List.of(order("C1", "REFUNDED", CAPPUCCINO, 5, Map.of()),
                order("C2", "CANCELLED", CAPPUCCINO, 5, Map.of()));

        var picks = recommender.recommend(context(orders, List.of()), 3);

        assertThat(picks).noneMatch(p -> p.reason().getEn().startsWith("You"));
    }
}
