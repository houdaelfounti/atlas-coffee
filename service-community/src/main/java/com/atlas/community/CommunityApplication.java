package com.atlas.community;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.cloud.openfeign.EnableFeignClients;

/**
 * Coffee spaces: Study Club, Family &amp; Little Ones, Latte Art &amp; Home Brewing, Tea &amp; Matcha. Each space
 * has a members' feed where customers post (optionally with a drink card that opens the same drink in the
 * menu), comment, like and report; staff hide and restore posts. The spaces themselves are configuration.
 */
@SpringBootApplication(scanBasePackages = "com.atlas")
@MapperScan("com.atlas.community.feed.mapper")
@EnableDiscoveryClient
@EnableFeignClients(basePackages = "com.atlas.community.client")
@ConfigurationPropertiesScan("com.atlas.community.config")
public class CommunityApplication {
    public static void main(String[] args) {
        SpringApplication.run(CommunityApplication.class, args);
    }
}
