package com.atlas.flash.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

/** One clock in the store's zone, so drop times are local times and tests can fix "now". */
@Configuration
public class ClockConfig {

    @Bean
    public Clock clock(FlashProperties properties) {
        return Clock.system(ZoneId.of(properties.getZone()));
    }
}
