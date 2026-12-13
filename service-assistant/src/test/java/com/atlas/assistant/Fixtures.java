package com.atlas.assistant;

import com.atlas.assistant.chat.CustomerContext;
import com.atlas.common.dto.CatalogItemDTO;
import com.atlas.common.dto.LocalizedText;
import com.atlas.common.dto.OrderHistoryDTO;
import com.atlas.common.dto.PopularItemDTO;
import com.atlas.common.dto.PricedOption;
import com.atlas.common.dto.StoreHoursDTO;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** A small menu and order history in the shared contracts, shaped like the real seed data. */
public final class Fixtures {

    public static final long LATTE = 1, AMERICANO = 3, CAPPUCCINO = 4, COLD_BREW = 6, MACCHIATO = 8,
            COCONUT_LATTE = 9, MATCHA = 7, CROISSANT = 22;

    private Fixtures() {
    }

    public static List<CatalogItemDTO> menu() {
        Map<String, List<String>> drink = Map.of("SIZE", List.of("M", "L"), "TEMP", List.of("ICED", "HOT"),
                "MILK", List.of("WHOLE", "OAT"));
        return List.of(
                item(LATTE, "COFFEE", "Latte", "拿铁", "28", 3, true, List.of("BEST_SELLER"), drink),
                item(AMERICANO, "COFFEE", "Americano", "美式", "22", 60, true, List.of(), drink),
                item(CAPPUCCINO, "COFFEE", "Cappuccino", "卡布奇诺", "26", 40, true, List.of(),
                        Map.of("TEMP", List.of("HOT"))),
                item(COLD_BREW, "COFFEE", "Cold Brew", "冷萃", "25", 0, true, List.of(), Map.of("TEMP", List.of("ICED"))),
                item(MATCHA, "TEA", "Matcha Latte", "抹茶拿铁", "30", 40, true, List.of(), drink),
                item(MACCHIATO, "COFFEE", "Caramel Macchiato", "焦糖玛奇朵", "29", 40, false, List.of(), drink),
                item(COCONUT_LATTE, "SIGNATURE", "Coconut Latte", "生椰拿铁", "29", 40, true, List.of("NEW"), drink),
                item(CROISSANT, "BAKERY", "Butter Croissant", "黄油可颂", "15", 20, true, List.of(), Map.of()));
    }

    public static CatalogItemDTO item(long id, String category, String en, String zh, String price, int stock,
                                      boolean onSale, List<String> tags, Map<String, List<String>> options) {
        return new CatalogItemDTO(id, category, new LocalizedText(category, category), new LocalizedText(en, zh),
                new LocalizedText(en + " description", zh + "介绍"), en.toLowerCase(), tags, new BigDecimal(price),
                stock, onSale, options);
    }

    public static OrderHistoryDTO order(String orderNo, String status, Object... lines) {
        List<OrderHistoryDTO.Item> items = new ArrayList<>();
        for (int i = 0; i < lines.length; i += 3) {
            long id = (Long) lines[i];
            int quantity = (Integer) lines[i + 1];
            @SuppressWarnings("unchecked")
            Map<String, String> options = (Map<String, String>) lines[i + 2];
            List<PricedOption> chosen = new ArrayList<>();
            options.forEach((g, c) -> chosen.add(new PricedOption(g, c, new LocalizedText(c, c), BigDecimal.ZERO)));
            items.add(new OrderHistoryDTO.Item(id, new LocalizedText("Item " + id, "商品" + id), chosen, quantity));
        }
        boolean waiting = "PAID".equals(status) || "PREPARING".equals(status);
        return new OrderHistoryDTO(orderNo, status, LocalDateTime.now(), new BigDecimal("28.00"),
                waiting ? 1 : null, waiting ? 3 : null, items);
    }

    public static CustomerContext context(List<OrderHistoryDTO> orders, List<PopularItemDTO> popular) {
        return new CustomerContext(1L, menu(), orders, true, popular,
                new StoreHoursDTO("08:00 to 22:00", 8, 22, "Asia/Shanghai", true));
    }
}
