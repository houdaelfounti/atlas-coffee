package com.atlas.menu.service;

import com.atlas.common.dto.OrderItemRequest;
import com.atlas.common.dto.PricedItem;
import com.atlas.menu.vo.DrinkVO;
import com.atlas.menu.vo.MenuVO;

import java.util.List;

public interface MenuService {

    /** Categories, option groups and every item, cached. */
    MenuVO getMenu();

    DrinkVO getDrink(Long id);

    /**
     * Validates every line (item exists and is on sale, every chosen option is offered for it) and prices it:
     * unit price = base price + option surcharges (BR-02, BR-04). Missing options take the item's default.
     */
    List<PricedItem> priceItems(List<OrderItemRequest> items);

    /** Deducts stock per item, all or nothing; throws OUT_OF_STOCK if anything is missing. Options are ignored. */
    boolean deductStock(List<OrderItemRequest> items);

    /** Gives stock back (compensation, cancel, timeout). */
    boolean restoreStock(List<OrderItemRequest> items);
}
