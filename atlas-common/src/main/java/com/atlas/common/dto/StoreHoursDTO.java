package com.atlas.common.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Opening hours and whether the store takes orders right now (service-order, internal). */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class StoreHoursDTO {

    /** e.g. "08:00 to 22:00" */
    private String hours;
    private Integer openHour;
    private Integer closeHour;
    private String zone;
    private Boolean openNow;
}
