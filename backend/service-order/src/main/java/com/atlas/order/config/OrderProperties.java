package com.atlas.order.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Order rules bound from atlas.order.* */
@Data
@ConfigurationProperties(prefix = "atlas.order")
public class OrderProperties {

    /** Minutes before an unpaid CREATED order is cancelled (BR-09, used in step 3). */
    private int timeoutMinutes = 10;

    /** Minutes a flash-drop order may stay unpaid (BR-33): shorter, so an unpaid cup goes back to the crowd. */
    private int flashPayMinutes = 5;

    private int pickupCodeLength = 4;

    /** BR-03: at most this many of one item per order, whatever the options (2 Large + 9 Medium Lattes = 11). */
    private int maxCupsPerLine = 10;

    /** BR-03: at most this many items per order. */
    private int maxCupsPerOrder = 20;

    /**
     * Seconds the bar needs per item, for the customer's wait estimate: (items ahead + own items) x this.
     * Refreshable from Nacos Config.
     */
    private int prepSecondsPerItem = 90;

    /** How long an unpaid order may wait for payment: flash-drop orders have their own, shorter window. */
    public int payMinutes(boolean flashOrder) {
        return flashOrder ? flashPayMinutes : timeoutMinutes;
    }
}
