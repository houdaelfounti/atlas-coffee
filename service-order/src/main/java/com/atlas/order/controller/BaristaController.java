package com.atlas.order.controller;

import com.atlas.common.auth.Caller;
import com.atlas.common.constant.AuthHeaders;
import com.atlas.common.result.Result;
import com.atlas.order.service.OrderLifecycleService;
import com.atlas.order.vo.OrderVO;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Barista side of the lifecycle. Every endpoint requires role BARISTA (AC-17). */
@RestController
@RequestMapping("/order")
@RequiredArgsConstructor
public class BaristaController {

    private final OrderLifecycleService lifecycleService;

    @GetMapping("/queue")
    public Result<List<OrderVO>> queue(@RequestHeader(value = AuthHeaders.USER_ROLE, required = false) String role) {
        Caller.requireBarista(role);
        return Result.ok(lifecycleService.queue());
    }

    @PostMapping("/prepare/{orderNo}")
    public Result<OrderVO> prepare(@PathVariable String orderNo,
                                   @RequestHeader(value = AuthHeaders.USER_ROLE, required = false) String role) {
        Caller.requireBarista(role);
        return Result.ok(lifecycleService.prepare(orderNo));
    }

    @PostMapping("/ready/{orderNo}")
    public Result<OrderVO> ready(@PathVariable String orderNo,
                                 @RequestHeader(value = AuthHeaders.USER_ROLE, required = false) String role) {
        Caller.requireBarista(role);
        return Result.ok(lifecycleService.ready(orderNo));
    }

    @PostMapping("/pickup/{orderNo}/{code}")
    public Result<OrderVO> pickup(@PathVariable String orderNo, @PathVariable String code,
                                  @RequestHeader(value = AuthHeaders.USER_ROLE, required = false) String role) {
        Caller.requireBarista(role);
        return Result.ok(lifecycleService.pickup(orderNo, code));
    }
}
