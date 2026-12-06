package com.atlas.order.controller;

import com.atlas.common.exception.BizException;
import com.atlas.common.result.ResultCode;

/** Checks on the identity headers the gateway sets (X-User-Id, X-User-Role). */
final class Caller {

    static final String ROLE_BARISTA = "BARISTA";

    private Caller() {
    }

    static Long requireUser(Long userId) {
        if (userId == null) {
            throw new BizException(ResultCode.UNAUTHORIZED);
        }
        return userId;
    }

    static void requireBarista(String role) {
        if (!ROLE_BARISTA.equals(role)) {
            throw new BizException(ResultCode.FORBIDDEN, "Only baristas can do this");
        }
    }
}
