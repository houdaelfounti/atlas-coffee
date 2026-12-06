package com.atlas.order.client;

import com.atlas.common.exception.BizException;
import com.atlas.common.result.Result;
import com.atlas.common.result.ResultCode;
import feign.FeignException;
import lombok.extern.slf4j.Slf4j;

import java.util.function.Supplier;

/**
 * Unwraps a remote {@link Result}. Downstream services answer HTTP 200 with a business code in the
 * body, so a non-success code is re-thrown as the same BizException the caller would have seen.
 * Transport failures (service down, no instance in Nacos, timeout, non-2xx) become SERVICE_UNAVAILABLE.
 */
@Slf4j
public final class Remote {

    private Remote() {
    }

    public static <T> T call(String service, Supplier<Result<T>> call) {
        Result<T> result;
        try {
            result = call.get();
        } catch (FeignException e) {
            log.error("Remote call to {} failed: {}", service, e.getMessage());
            throw new BizException(ResultCode.SERVICE_UNAVAILABLE);
        }
        if (result == null) {
            log.error("Remote call to {} returned an empty body", service);
            throw new BizException(ResultCode.SERVICE_UNAVAILABLE);
        }
        if (result.getCode() != ResultCode.SUCCESS.getCode()) {
            throw new BizException(result.getCode(), result.getMessage());
        }
        return result.getData();
    }
}
