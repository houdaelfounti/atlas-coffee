package com.atlas.order.controller;

import com.atlas.common.result.Result;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/order")
public class OrderController {

    @Value("${server.port}")
    private int port;

    /** Liveness probe: tells which instance answered. */
    @GetMapping("/port")
    public Result<Integer> port() {
        return Result.ok(port);
    }
}
