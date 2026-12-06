package com.atlas.order.controller;

import com.atlas.common.constant.AuthHeaders;
import com.atlas.common.exception.BizException;
import com.atlas.common.result.Result;
import com.atlas.common.result.ResultCode;
import com.atlas.order.dto.PlaceOrderRequest;
import com.atlas.order.service.OrderService;
import com.atlas.order.vo.OrderVO;
import com.atlas.order.vo.PlaceOrderVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Identity comes from the X-User-Id / X-User-Role headers set by the gateway after JWT checking.
 * Until the gateway exists (step 4), send them by hand when testing.
 */
@RestController
@RequestMapping("/order")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService orderService;

    @Value("${server.port}")
    private int port;

    @PostMapping("/place")
    public Result<PlaceOrderVO> place(@RequestHeader(value = AuthHeaders.USER_ID, required = false) Long userId,
                                      @Valid @RequestBody PlaceOrderRequest request) {
        return Result.ok(orderService.place(requireUser(userId), request));
    }

    @GetMapping("/my")
    public Result<List<OrderVO>> my(@RequestHeader(value = AuthHeaders.USER_ID, required = false) Long userId) {
        return Result.ok(orderService.listMine(requireUser(userId)));
    }

    /** Liveness probe: tells which instance answered. */
    @GetMapping("/port")
    public Result<Integer> port() {
        return Result.ok(port);
    }

    @GetMapping("/{orderNo}")
    public Result<OrderVO> detail(@PathVariable String orderNo,
                                  @RequestHeader(value = AuthHeaders.USER_ID, required = false) Long userId,
                                  @RequestHeader(value = AuthHeaders.USER_ROLE, required = false) String role) {
        return Result.ok(orderService.getDetail(orderNo, requireUser(userId), role));
    }

    private static Long requireUser(Long userId) {
        if (userId == null) {
            throw new BizException(ResultCode.UNAUTHORIZED);
        }
        return userId;
    }
}
