package com.atlas.common.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * One menu item as other services see it (service-menu GET /menu/catalog, internal). Flat on purpose:
 * consumers such as service-assistant need names, price, availability and which options exist, not the
 * menu's own view classes.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CatalogItemDTO {

    private Long id;
    private String category;
    private LocalizedText categoryName;
    private LocalizedText name;
    private LocalizedText description;
    /** Picture key for the front end's drawn art. */
    private String image;
    private List<String> tags;
    /** Base price; option surcharges come on top. */
    private BigDecimal price;
    private Integer stock;
    private Boolean onSale;
    /** Option group code -> value codes offered for this item, e.g. SIZE -> [M, L]. */
    private Map<String, List<String>> options;
}
