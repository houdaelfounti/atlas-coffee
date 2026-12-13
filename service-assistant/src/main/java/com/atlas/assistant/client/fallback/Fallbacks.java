package com.atlas.assistant.client.fallback;

import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.alibaba.csp.sentinel.slots.block.degrade.DegradeException;
import com.atlas.common.result.Result;
import com.atlas.common.result.ResultCode;
import lombok.extern.slf4j.Slf4j;

/** A failed Feign call answers SERVICE_UNAVAILABLE instead of throwing (see service-order's Fallbacks). */
@Slf4j
public final class Fallbacks {

    private Fallbacks() {
    }

    public static <T> Result<T> unavailable(String service, String call, Throwable cause) {
        if (cause instanceof DegradeException) {
            log.warn("Fallback {} {}: circuit breaker OPEN, call skipped", service, call);
        } else if (BlockException.isBlockException(cause)) {
            log.warn("Fallback {} {}: blocked by Sentinel", service, call);
        } else {
            log.warn("Fallback {} {}: call failed ({}: {})", service, call, cause.getClass().getSimpleName(), cause.getMessage());
        }
        return Result.fail(ResultCode.SERVICE_UNAVAILABLE.getCode(), service + " is unavailable");
    }
}
