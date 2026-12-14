package com.atlas.common.util;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;

/**
 * Issues and validates JWTs used between the front end, the gateway and the services.
 *
 * <p>The signing key comes from the {@code JWT_SECRET} environment variable (or {@code -DJWT_SECRET=...}).
 * service-user and api-gateway must run with the same value. The fallback below is for local
 * development only, so the project runs on a clean machine; set a real secret anywhere else.
 */
@Component
public class JwtUtil {

    /** Development-only fallback. HS256 needs at least 32 bytes, so this is deliberately long. */
    private static final String DEV_ONLY_SECRET = "dev-only-insecure-jwt-secret-change-me";

    private final SecretKey key;

    /** Token validity in milliseconds (default 24 hours). */
    private final long expiration;

    public JwtUtil(@Value("${JWT_SECRET:" + DEV_ONLY_SECRET + "}") String secret,
                   @Value("${atlas.jwt.expiration:86400000}") long expiration) {
        // Throws WeakKeyException at startup (not at first login) if the secret is shorter than 32 bytes.
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expiration = expiration;
    }

    public String createToken(Long userId, String username, String role) {
        Map<String, Object> claims = new HashMap<>();
        claims.put("uid", userId);
        claims.put("role", role);
        Date now = new Date();
        return Jwts.builder()
                .claims(claims)
                .subject(username)
                .issuedAt(now)
                .expiration(new Date(now.getTime() + expiration))
                .signWith(key)
                .compact();
    }

    public Claims parse(String token) {
        return Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public boolean validate(String token) {
        try {
            parse(token);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public Long getUserId(String token) {
        Object uid = parse(token).get("uid");
        return uid == null ? null : ((Number) uid).longValue();
    }

    public String getUsername(String token) {
        return parse(token).getSubject();
    }

    public String getRole(String token) {
        Object role = parse(token).get("role");
        return role == null ? null : role.toString();
    }
}
