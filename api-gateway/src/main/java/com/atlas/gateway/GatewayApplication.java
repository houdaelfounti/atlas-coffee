package com.atlas.gateway;

import com.atlas.common.util.JwtUtil;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.context.annotation.Import;

/**
 * Single entry point for the front end. Scans only com.atlas.gateway: atlas-common's
 * GlobalExceptionHandler is written for Spring MVC services, so only JwtUtil is imported.
 */
@SpringBootApplication
@EnableDiscoveryClient
@ConfigurationPropertiesScan
@Import(JwtUtil.class)
public class GatewayApplication {
    public static void main(String[] args) {
        SpringApplication.run(GatewayApplication.class, args);
    }
}
