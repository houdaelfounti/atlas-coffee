package com.atlas.assistant;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.cloud.openfeign.EnableFeignClients;

/**
 * Chat assistant for customers: drink suggestions from their history and the menu, answers about orders
 * and opening hours, and support tickets that staff answer. Talks to the language model (Qwen) over HTTP
 * and falls back to rule-based answers when it is not configured or not reachable.
 */
@SpringBootApplication(scanBasePackages = "com.atlas")
@MapperScan("com.atlas.assistant.support.mapper")
@EnableDiscoveryClient
@EnableFeignClients(basePackages = "com.atlas.assistant.client")
@ConfigurationPropertiesScan("com.atlas.assistant.config")
public class AssistantApplication {
    public static void main(String[] args) {
        SpringApplication.run(AssistantApplication.class, args);
    }
}
