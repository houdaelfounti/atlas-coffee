package com.atlas.promo;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.cloud.openfeign.EnableFeignClients;

@SpringBootApplication(scanBasePackages = "com.atlas")
@MapperScan("com.atlas.promo.advent")
@EnableDiscoveryClient
@EnableFeignClients(basePackages = "com.atlas.promo.client")
@ConfigurationPropertiesScan("com.atlas.promo.config")
public class PromoApplication {
    public static void main(String[] args) {
        SpringApplication.run(PromoApplication.class, args);
    }
}
