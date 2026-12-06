package com.atlas.gateway.filter;

import com.atlas.common.constant.AuthHeaders;
import com.atlas.common.result.Result;
import com.atlas.common.result.ResultCode;
import com.atlas.common.util.JwtUtil;
import com.atlas.gateway.config.GatewayAuthProperties;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;

/**
 * Runs on every routed request, before load balancing:
 * <ol>
 *   <li>removes any X-User-Id / X-User-Role sent by the client (they could be forged);</li>
 *   <li>lets public paths and CORS preflight through;</li>
 *   <li>otherwise requires a valid "Authorization: Bearer &lt;jwt&gt;" and answers 401 if it is missing or bad;</li>
 *   <li>forwards the user id and role from the token as X-User-Id / X-User-Role.</li>
 * </ol>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AuthGlobalFilter implements GlobalFilter, Ordered {

    private static final String BEARER = "Bearer ";

    private final JwtUtil jwtUtil;
    private final GatewayAuthProperties authProperties;
    private final ObjectMapper objectMapper;
    private final AntPathMatcher pathMatcher = new AntPathMatcher();

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        ServerHttpRequest.Builder forwarded = request.mutate().headers(headers -> {
            headers.remove(AuthHeaders.USER_ID);
            headers.remove(AuthHeaders.USER_ROLE);
        });

        String path = request.getURI().getPath();
        if (HttpMethod.OPTIONS.equals(request.getMethod()) || isPublic(path)) {
            return chain.filter(exchange.mutate().request(forwarded.build()).build());
        }

        String authorization = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (authorization == null || !authorization.startsWith(BEARER)) {
            return reject(exchange, "no Bearer token");
        }
        Claims claims;
        try {
            claims = jwtUtil.parse(authorization.substring(BEARER.length()).trim());
        } catch (JwtException | IllegalArgumentException e) {
            return reject(exchange, "invalid or expired token (" + e.getClass().getSimpleName() + ")");
        }
        Object uid = claims.get("uid");
        if (!(uid instanceof Number userId)) {
            return reject(exchange, "token has no user id");
        }
        Object role = claims.get("role");

        forwarded.header(AuthHeaders.USER_ID, String.valueOf(userId.longValue()))
                .header(AuthHeaders.USER_ROLE, role == null ? "" : role.toString());
        return chain.filter(exchange.mutate().request(forwarded.build()).build());
    }

    /** Before the load balancer and routing filters. */
    @Override
    public int getOrder() {
        return -100;
    }

    private boolean isPublic(String path) {
        return authProperties.getPublicPaths().stream().anyMatch(p -> pathMatcher.match(p, path));
    }

    private Mono<Void> reject(ServerWebExchange exchange, String reason) {
        ServerHttpRequest request = exchange.getRequest();
        log.info("401 {} {}: {}", request.getMethod(), request.getURI().getPath(), reason);

        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(HttpStatus.UNAUTHORIZED);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        byte[] body;
        try {
            body = objectMapper.writeValueAsBytes(Result.fail(ResultCode.UNAUTHORIZED));
        } catch (JsonProcessingException e) {
            body = "{\"code\":401,\"message\":\"Please log in first\",\"data\":null}".getBytes(StandardCharsets.UTF_8);
        }
        return response.writeWith(Mono.just(response.bufferFactory().wrap(body)));
    }
}
