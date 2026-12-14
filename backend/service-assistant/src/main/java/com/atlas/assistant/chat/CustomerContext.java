package com.atlas.assistant.chat;

import com.atlas.common.dto.CatalogItemDTO;
import com.atlas.common.dto.OrderHistoryDTO;
import com.atlas.common.dto.PopularItemDTO;
import com.atlas.common.dto.StoreHoursDTO;

import java.util.List;
import java.util.Optional;

/**
 * Everything the assistant knows for one message, loaded fresh from the other services. A part whose
 * service is down is empty (or null for the store), and the answers say less instead of failing.
 */
public record CustomerContext(Long userId, List<CatalogItemDTO> menu, List<OrderHistoryDTO> orders,
                              boolean ordersLoaded, List<PopularItemDTO> popular, StoreHoursDTO store) {

    public Optional<CatalogItemDTO> item(Long id) {
        return menu.stream().filter(i -> i.getId().equals(id)).findFirst();
    }

    /** Orderable now: on sale and in stock. */
    public static boolean orderable(CatalogItemDTO item) {
        return Boolean.TRUE.equals(item.getOnSale()) && item.getStock() != null && item.getStock() > 0;
    }

    /** Matches "#482706", "482706" or the full number against the customer's orders. */
    public Optional<OrderHistoryDTO> findOrder(String reference) {
        if (reference == null || reference.isBlank()) {
            return Optional.empty();
        }
        String ref = reference.replace("#", "").trim();
        return orders.stream()
                .filter(o -> o.getOrderNo().equals(ref) || (ref.length() >= 4 && o.getOrderNo().endsWith(ref)))
                .findFirst();
    }
}
