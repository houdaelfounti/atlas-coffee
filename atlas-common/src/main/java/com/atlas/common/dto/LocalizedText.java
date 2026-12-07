package com.atlas.common.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * A customer-facing text in English and Simplified Chinese. Both travel together, so the front end
 * switches language without a new request. A class, not a record: service-menu caches objects that
 * contain it in Redis with Jackson default typing, which needs non-final classes.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class LocalizedText {

    private String en;
    private String zh;
}
