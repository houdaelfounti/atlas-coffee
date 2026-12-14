package com.atlas.order.client.fallback;

import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.alibaba.csp.sentinel.slots.block.degrade.DegradeException;
import com.atlas.common.result.Result;
import com.atlas.common.result.ResultCode;
import lombok.extern.slf4j.Slf4j;

/**
 * What a Feign client answers when its call fails (provider down, timeout, 5xx) or Sentinel's circuit
 * breaker is open: a SERVICE_UNAVAILABLE result instead of an exception. Remote.call turns it into the
 * usual BizException, so the order flow stops cleanly before (or compensates after) any side effect.
 */
@Slf4j
final class Fallbacks {

    private Fallbacks() {
    }

    static <T> Result<T> unavailable(String service, String call, Throwable cause) {
        if (cause instanceof DegradeException) {
            log.warn("Fallback {} {}: circuit breaker OPEN, call skipped", service, call);
            return Result.fail(ResultCode.SERVICE_UNAVAILABLE.getCode(),
                    label(service) + " is unavailable (circuit open), please try again in a few seconds");
        }
        if (BlockException.isBlockException(cause)) {
            log.warn("Fallback {} {}: blocked by Sentinel ({})", service, call, cause.getClass().getSimpleName());
        } else {
            log.warn("Fallback {} {}: call failed ({}: {})", service, call,
                    cause.getClass().getSimpleName(), cause.getMessage());
        }
        return Result.fail(ResultCode.SERVICE_UNAVAILABLE.getCode(),
                label(service) + " is unavailable, please try again later");
    }

    private static String label(String service) {
        return switch (service) {
            case "service-menu" -> "The menu service";
            case "service-user" -> "The user service";
            case "service-promo" -> "The promotions service";
            case "service-flash" -> "The flash sale service";
            default -> service;
        };
    }
}
