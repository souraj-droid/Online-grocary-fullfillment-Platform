package com.freshcart.gateway.filter;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Simple in-memory rate limiter for auth endpoints (brute-force protection).
 * Limits requests per IP to prevent credential stuffing.
 * For production, replace with Redis-backed rate limiting.
 */
@Component
public class RateLimitFilter implements GlobalFilter, Ordered {

    private static final Logger log = LoggerFactory.getLogger(RateLimitFilter.class);

    // 5 requests per minute per IP for auth endpoints
    private static final int MAX_REQUESTS = 5;
    private static final long WINDOW_SECONDS = 60;

    private final Map<String, RateWindow> windows = new ConcurrentHashMap<>();

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, org.springframework.cloud.gateway.filter.GatewayFilterChain chain) {
        String path = exchange.getRequest().getURI().getPath();

        // Only rate-limit auth endpoints
        if (!path.startsWith("/api/auth/login") && !path.startsWith("/api/auth/register")) {
            return chain.filter(exchange);
        }

        String ip = exchange.getRequest().getRemoteAddress().getHostString();
        RateWindow window = windows.computeIfAbsent(ip, k -> new RateWindow());

        synchronized (window) {
            if (window.isExpired()) {
                window.reset();
            }
            if (window.count >= MAX_REQUESTS) {
                log.warn("Rate limit exceeded for IP {} on {}", ip, path);
                exchange.getResponse().setStatusCode(HttpStatus.TOO_MANY_REQUESTS);
                exchange.getResponse().getHeaders().add("Retry-After", String.valueOf(WINDOW_SECONDS));
                return exchange.getResponse().setComplete();
            }
            window.count++;
        }

        return chain.filter(exchange);
    }

    @Override
    public int getOrder() {
        return -101; // Before JWT filter (-100)
    }

    private static class RateWindow {
        int count = 0;
        Instant resetAt = Instant.now().plusSeconds(WINDOW_SECONDS);

        boolean isExpired() {
            return Instant.now().isAfter(resetAt);
        }

        void reset() {
            count = 0;
            resetAt = Instant.now().plusSeconds(WINDOW_SECONDS);
        }
    }
}
