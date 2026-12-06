package com.atlas.common.constant;

/**
 * Headers the gateway adds after it has verified the JWT. Services read the caller's identity
 * from these headers only, never from the request body.
 */
public final class AuthHeaders {

    public static final String USER_ID = "X-User-Id";
    public static final String USER_ROLE = "X-User-Role";

    private AuthHeaders() {
    }
}
