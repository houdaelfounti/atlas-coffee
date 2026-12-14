package com.atlas.order.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Opening hours (BR-01). Bound from atlas.store.*; later refreshable from Nacos Config. */
@Data
@ConfigurationProperties(prefix = "atlas.store")
public class StoreProperties {

    /** First hour orders are accepted, inclusive (0-23). */
    private int openHour = 8;

    /** Hour orders stop, exclusive (1-24). 22 means the last order is at 21:59. */
    private int closeHour = 22;

    private String zone = "Asia/Shanghai";
}
