package com.fitcrm.gateway.filter;

import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.cloud.gateway.filter.factory.AbstractGatewayFilterFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class JwtAuthGatewayFilterGatewayFilterFactory
        extends AbstractGatewayFilterFactory<Object> {

    @Value("${security.jwt.signing-key}")
    private String signingKey;

    private static final List<String> TRUSTED_HEADERS = List.of(
            "X-User-Id",
            "X-User-Email",
            "X-User-Role"
    );

    @Override
    public GatewayFilter apply(Object config) {
        return (exchange, chain) -> {

            String token = extractToken(exchange);

            if (token == null) {
                return unauthorized(exchange, "Missing Authorization header");
            }

            try {
                Algorithm alg = Algorithm.HMAC512(signingKey);
                var decoded = JWT.require(alg).build().verify(token);

                Long userId = decoded.getClaim("user_id").asLong();
                String email = decoded.getSubject();
                String role = decoded.getClaim("role").asString();

                return chain.filter(
                        exchange.mutate()
                                .request(builder -> {
                                    builder.headers(headers -> TRUSTED_HEADERS.forEach(headers::remove));

                                    builder.header("X-User-Id", String.valueOf(userId))
                                            .header("X-User-Email", email)
                                            .header("X-User-Role", role);
                                })
                                .build()
                );

            } catch (Exception e) {
                log.warn("Invalid JWT ({}): {}", e.getClass().getSimpleName(), e.getMessage());
                return unauthorized(exchange, "Invalid or expired token");
            }
        };
    }

    private String extractToken(ServerWebExchange exchange) {
        String header = exchange.getRequest().getHeaders().getFirst("Authorization");
        if (header == null || !header.startsWith("Bearer ")) return null;
        return header.substring(7);
    }

    private Mono<Void> unauthorized(ServerWebExchange exchange, String message) {
        exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
        return exchange.getResponse().setComplete();
    }
}