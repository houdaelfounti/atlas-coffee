package com.atlas.flash;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Flash drops (限时秒杀): at a set time a few cups of one drink go on sale far below the menu price, one per
 * customer. Everything the crowd touches is in Redis (one Lua script per step), so thousands of taps never
 * reach a database; only the winners go on to service-order, which turns a claim into a normal order.
 * A separate service so a flash crowd cannot use up the threads that normal ordering needs (bulkhead).
 */
@SpringBootApplication(scanBasePackages = "com.atlas")
@EnableDiscoveryClient
@EnableScheduling
@ConfigurationPropertiesScan("com.atlas.flash.config")
public class FlashApplication {
    public static void main(String[] args) {
        SpringApplication.run(FlashApplication.class, args);
    }
}
