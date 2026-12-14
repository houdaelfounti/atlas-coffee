package com.atlas.assistant.client;

import com.atlas.common.exception.BizException;
import com.atlas.common.result.Result;
import com.atlas.common.result.ResultCode;
import feign.FeignException;
import lombok.extern.slf4j.Slf4j;

import java.util.function.Supplier;

/** Unwraps a remote {@link Result}: a business code comes back as the same BizException, a transport failure as 503. */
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
            throw new BizException(ResultCode.SERVICE_UNAVAILABLE);
        }
        if (result.getCode() != ResultCode.SUCCESS.getCode()) {
            throw new BizException(result.getCode(), result.getMessage());
        }
        return result.getData();
    }
}
