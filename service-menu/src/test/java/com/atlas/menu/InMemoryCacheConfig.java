package com.atlas.menu;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.cache.CacheManager;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * Lets the service tests run without Redis. Every test class imports this and uses the same
 * {@code @SpringBootTest} properties, so they share one application context (and one in-memory H2,
 * whose seed script can only run once).
 */
@TestConfiguration
public class InMemoryCacheConfig {

    public static final String NO_NACOS_1 = "spring.cloud.nacos.discovery.enabled=false";
    public static final String NO_NACOS_2 = "spring.cloud.service-registry.auto-registration.enabled=false";

    @Bean
    @Primary
    CacheManager inMemoryCacheManager() {
        return new ConcurrentMapCacheManager();
    }
}
