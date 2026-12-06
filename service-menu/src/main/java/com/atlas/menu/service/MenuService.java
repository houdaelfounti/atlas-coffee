package com.atlas.menu.service;

import com.atlas.common.dto.OrderItemRequest;
import com.atlas.common.dto.PricedItem;
import com.atlas.menu.entity.Drink;

import java.util.List;

public interface MenuService {

    List<Drink> listAll();

    Drink getById(Long id);

    /** Validate items exist and are on sale, then return them with prices and line totals. */
    List<PricedItem> priceItems(List<OrderItemRequest> items);

    /** Deduct stock for every item in one transaction; throws OUT_OF_STOCK if any cup is missing. */
    boolean deductStock(List<OrderItemRequest> items);

    /** Restore stock for every item (compensation). */
    boolean restoreStock(List<OrderItemRequest> items);
}
