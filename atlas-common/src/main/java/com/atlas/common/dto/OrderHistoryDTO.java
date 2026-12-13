package com.atlas.common.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * A customer's order as other services see it (service-order GET /internal/orders/history). Never carries
 * the pickup code.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class OrderHistoryDTO {

    private String orderNo;
    private String status;
    private LocalDateTime createTime;
    private BigDecimal payAmount;
    /** Only while the order waits at the bar (PAID, PREPARING); null otherwise. */
    private Integer ordersAhead;
    private Integer waitMinutes;
    private List<Item> items;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Item {
        private Long drinkId;
        private LocalizedText name;
        private List<PricedOption> options;
        private Integer quantity;
    }
}
