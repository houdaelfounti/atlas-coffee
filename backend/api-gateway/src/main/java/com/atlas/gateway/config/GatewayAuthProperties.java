package com.atlas.gateway.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

@Data
@ConfigurationProperties(prefix = "atlas.gateway")
public class GatewayAuthProperties {

    /** Ant-style paths reachable without a JWT. Everything else needs "Authorization: Bearer <token>". */
    private List<String> publicPaths = new ArrayList<>();
}
