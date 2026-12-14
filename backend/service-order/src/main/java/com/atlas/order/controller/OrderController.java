package com.atlas.order.controller;

import com.atlas.common.auth.Caller;
import com.atlas.common.constant.AuthHeaders;
import com.atlas.common.result.Result;
import com.atlas.order.dto.PlaceOrderRequest;
import com.atlas.order.service.OrderLifecycleService;
import com.atlas.order.service.OrderService;
import com.atlas.order.vo.OrderVO;
import com.atlas.order.vo.PlaceOrderVO;
import com.atlas.order.vo.QuoteVO;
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
    private final OrderLifecycleService lifecycleService;

    @Value("${server.port}")
    private int port;

    @PostMapping("/place")
    public Result<PlaceOrderVO> place(@RequestHeader(value = AuthHeaders.USER_ID, required = false) Long userId,
                                      @Valid @RequestBody PlaceOrderRequest request) {
        return Result.ok(orderService.place(Caller.requireUser(userId), request));
    }

    /**
     * A flash-drop order (BR-33): the cup the customer won in run {@code instance} (from service-flash's grab),
     * at the drop price, to be paid within atlas.order.flash-pay-minutes. Nothing else can be in it.
     */
    @PostMapping("/flash/{instance}")
    public Result<PlaceOrderVO> placeFlash(@PathVariable String instance,
                                           @RequestHeader(value = AuthHeaders.USER_ID, required = false) Long userId) {
        return Result.ok(orderService.placeFlash(Caller.requireUser(userId), instance));
    }

    /** The cart's price right now, with offers and hints; reserves nothing (BR-20). */
    @PostMapping("/quote")
    public Result<QuoteVO> quote(@RequestHeader(value = AuthHeaders.USER_ID, required = false) Long userId,
                                 @Valid @RequestBody PlaceOrderRequest request) {
        return Result.ok(orderService.quote(Caller.requireUser(userId), request));
    }

    @GetMapping("/my")
    public Result<List<OrderVO>> my(@RequestHeader(value = AuthHeaders.USER_ID, required = false) Long userId) {
        return Result.ok(orderService.listMine(Caller.requireUser(userId)));
    }

    @PostMapping("/pay/{orderNo}")
    public Result<OrderVO> pay(@PathVariable String orderNo,
                               @RequestHeader(value = AuthHeaders.USER_ID, required = false) Long userId) {
        return Result.ok(lifecycleService.pay(orderNo, Caller.requireUser(userId)));
    }

    @PostMapping("/cancel/{orderNo}")
    public Result<OrderVO> cancel(@PathVariable String orderNo,
                                  @RequestHeader(value = AuthHeaders.USER_ID, required = false) Long userId) {
        return Result.ok(lifecycleService.cancel(orderNo, Caller.requireUser(userId)));
    }

    /** Cancel a paid order before the barista starts it: payment, coupon and stock come back. */
    @PostMapping("/refund/{orderNo}")
    public Result<OrderVO> refund(@PathVariable String orderNo,
                                  @RequestHeader(value = AuthHeaders.USER_ID, required = false) Long userId) {
        return Result.ok(lifecycleService.refund(orderNo, Caller.requireUser(userId)));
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
        return Result.ok(orderService.getDetail(orderNo, Caller.requireUser(userId), role));
    }
}
