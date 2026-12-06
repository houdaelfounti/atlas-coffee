package com.atlas.common.auth;

import com.atlas.common.exception.BizException;
import com.atlas.common.result.ResultCode;

/**
 * Checks on the identity headers the gateway sets after verifying the JWT (X-User-Id, X-User-Role).
 * A missing user id means the request did not come through the gateway with a valid token.
 */
public final class Caller {

    public static final String ROLE_BARISTA = "BARISTA";

    private Caller() {
    }

    public static Long requireUser(Long userId) {
        if (userId == null) {
            throw new BizException(ResultCode.UNAUTHORIZED);
        }
        return userId;
    }

    public static void requireBarista(String role) {
        if (!ROLE_BARISTA.equals(role)) {
            throw new BizException(ResultCode.FORBIDDEN, "Only baristas can do this");
        }
    }
}
