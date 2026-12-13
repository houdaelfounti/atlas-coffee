package com.atlas.common.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** "Add a pastry to get Study Session": an offer the cart misses by one item. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class OfferHintDTO {

    private String offerCode;
    private LocalizedText offerName;
    /** What to add, e.g. "a pastry" / "一份烘焙". */
    private LocalizedText add;
}
