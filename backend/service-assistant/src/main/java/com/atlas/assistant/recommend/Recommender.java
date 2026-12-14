package com.atlas.assistant.recommend;

import com.atlas.assistant.chat.CustomerContext;
import com.atlas.assistant.chat.SuggestionVO;
import com.atlas.common.dto.CatalogItemDTO;
import com.atlas.common.dto.LocalizedText;
import com.atlas.common.dto.OrderHistoryDTO;
import com.atlas.common.dto.PopularItemDTO;
import com.atlas.common.dto.PricedOption;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Predicate;

/**
 * "For you" picks, with a reason for each. A plain score anyone can explain at the defense:
 * <pre>
 *   3 x times the customer ordered it (up to 5)
 * + 2.5 / 2 / 1.5 / 1 for the 1st / 2nd / 3rd / other place in this week's most ordered items
 * + 2 for a best seller, + 1.5 for a new item
 * </pre>
 * Only orderable items (on sale, in stock). At most two picks come from the customer's own history, so
 * there is always something new to try. A repeat pick pre-selects the customer's usual options.
 */
@Component
public class Recommender {

    private static final int MAX_FROM_HISTORY = 2;
    private static final double[] POPULAR_BONUS = {2.5, 2, 1.5};

    public List<SuggestionVO> recommend(CustomerContext ctx, int limit) {
        return recommend(ctx, limit, item -> true);
    }

    /** Same, among the items {@code filter} accepts (a category, "iced", ...). */
    public List<SuggestionVO> recommend(CustomerContext ctx, int limit, Predicate<CatalogItemDTO> filter) {
        Map<Long, Integer> timesOrdered = new HashMap<>();
        Map<Long, Map<Map<String, String>, Integer>> optionChoices = new HashMap<>();
        for (OrderHistoryDTO order : ctx.orders()) {
            if ("CANCELLED".equals(order.getStatus()) || "REFUNDED".equals(order.getStatus())) {
                continue;
            }
            for (OrderHistoryDTO.Item line : order.getItems()) {
                timesOrdered.merge(line.getDrinkId(), line.getQuantity(), Integer::sum);
                optionChoices.computeIfAbsent(line.getDrinkId(), k -> new LinkedHashMap<>())
                        .merge(optionKey(line.getOptions()), line.getQuantity(), Integer::sum);
            }
        }
        Map<Long, Integer> popularRank = new HashMap<>();
        List<PopularItemDTO> popular = ctx.popular();
        for (int i = 0; i < popular.size(); i++) {
            popularRank.putIfAbsent(popular.get(i).getDrinkId(), i);
        }

        List<Scored> candidates = ctx.menu().stream()
                .filter(CustomerContext::orderable)
                .filter(filter)
                .map(item -> new Scored(item, score(item, timesOrdered, popularRank)))
                .sorted(Comparator.comparingDouble(Scored::score).reversed().thenComparing(s -> s.item().getId()))
                .toList();

        List<SuggestionVO> picks = new ArrayList<>();
        List<Scored> skipped = new ArrayList<>();
        int fromHistory = 0;
        for (Scored s : candidates) {
            if (picks.size() == limit) {
                break;
            }
            boolean repeat = timesOrdered.containsKey(s.item().getId());
            if (repeat && fromHistory == MAX_FROM_HISTORY) {
                skipped.add(s);
                continue;
            }
            fromHistory += repeat ? 1 : 0;
            picks.add(toSuggestion(s.item(), timesOrdered, popularRank, optionChoices));
        }
        // Few new items match the filter: fill up with more of the customer's favourites.
        for (Scored s : skipped) {
            if (picks.size() == limit) {
                break;
            }
            picks.add(toSuggestion(s.item(), timesOrdered, popularRank, optionChoices));
        }
        return picks;
    }

    private static double score(CatalogItemDTO item, Map<Long, Integer> timesOrdered, Map<Long, Integer> popularRank) {
        double score = 3.0 * Math.min(timesOrdered.getOrDefault(item.getId(), 0), 5);
        Integer rank = popularRank.get(item.getId());
        if (rank != null) {
            score += rank < POPULAR_BONUS.length ? POPULAR_BONUS[rank] : 1;
        }
        if (hasTag(item, "BEST_SELLER")) {
            score += 2;
        }
        if (hasTag(item, "NEW")) {
            score += 1.5;
        }
        return score;
    }

    private static SuggestionVO toSuggestion(CatalogItemDTO item, Map<Long, Integer> timesOrdered,
                                             Map<Long, Integer> popularRank,
                                             Map<Long, Map<Map<String, String>, Integer>> optionChoices) {
        int times = timesOrdered.getOrDefault(item.getId(), 0);
        Map<String, String> usual = times > 0 ? usualOptions(optionChoices.get(item.getId())) : null;
        return new SuggestionVO(item.getId(), item.getName(), item.getImage(), item.getPrice(),
                reason(item, times, popularRank.containsKey(item.getId())), usual);
    }

    private static LocalizedText reason(CatalogItemDTO item, int times, boolean popular) {
        if (times > 0) {
            return times == 1
                    ? new LocalizedText("You ordered it before", "你点过一次")
                    : new LocalizedText("You've ordered it " + times + " times", "你点过 " + times + " 次");
        }
        if (popular) {
            return new LocalizedText("Popular this week", "本周热门");
        }
        if (hasTag(item, "NEW")) {
            return new LocalizedText("New this season", "当季新品");
        }
        if (hasTag(item, "BEST_SELLER")) {
            return new LocalizedText("Best seller", "招牌热销");
        }
        return new LocalizedText("Worth a try", "值得一试");
    }

    private static boolean hasTag(CatalogItemDTO item, String tag) {
        return item.getTags() != null && item.getTags().contains(tag);
    }

    /** Group -> code, sorted, so the same choices in any order count as one combination. */
    private static Map<String, String> optionKey(List<PricedOption> options) {
        Map<String, String> sorted = new TreeMap<>();
        if (options != null) {
            options.forEach(o -> sorted.put(o.getGroup(), o.getCode()));
        }
        return sorted;
    }

    /** The combination ordered most often (ties: the first seen); null when the item has no options. */
    private static Map<String, String> usualOptions(Map<Map<String, String>, Integer> choices) {
        if (choices == null || choices.isEmpty()) {
            return null;
        }
        Map<String, String> usual = choices.entrySet().stream()
                .max(Map.Entry.comparingByValue()).orElseThrow().getKey();
        return usual.isEmpty() ? null : new LinkedHashMap<>(usual);
    }

    private record Scored(CatalogItemDTO item, double score) {
    }
}
