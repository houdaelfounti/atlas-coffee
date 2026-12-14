package com.atlas.common.exception;

import com.atlas.common.result.ResultCode;
import lombok.Getter;

@Getter
public class BizException extends RuntimeException {

    private final int code;

    public BizException(ResultCode resultCode) {
        super(resultCode.getMessage());
        this.code = resultCode.getCode();
    }

    public BizException(ResultCode resultCode, String message) {
        super(message);
        this.code = resultCode.getCode();
    }

    /** Re-throws a failure reported by another service with its original code and message. */
    public BizException(int code, String message) {
        super(message);
        this.code = code;
    }
}