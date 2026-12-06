package com.atlas.order.controller;

import com.atlas.common.result.Result;
import com.atlas.order.client.Remote;
import com.atlas.order.client.UserClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Load-balancing demo: service-order calls service-user by name through OpenFeign; Spring Cloud
 * LoadBalancer picks one of the instances registered in Nacos (round robin). Call it a few times with
 * two service-user instances running and userPort alternates between them.
 */
@Slf4j
@RestController
@RequestMapping("/order/lb")
@RequiredArgsConstructor
public class LoadBalancerDemoController {

    private final UserClient userClient;

    @Value("${server.port}")
    private int port;

    @GetMapping("/port")
    public Result<Map<String, Integer>> port() {
        Integer userPort = Remote.call("service-user", userClient::port);
        log.info("LB demo: service-order {} -> service-user {}", port, userPort);
        Map<String, Integer> ports = new LinkedHashMap<>();
        ports.put("orderPort", port);
        ports.put("userPort", userPort);
        return Result.ok(ports);
    }
}
