package com.atlas.menu.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "atlas.menu.seasons")
public class SeasonProperties {

    /** How long service-menu reuses service-promo's answer before asking again. */
    private int cacheSeconds = 30;
}
