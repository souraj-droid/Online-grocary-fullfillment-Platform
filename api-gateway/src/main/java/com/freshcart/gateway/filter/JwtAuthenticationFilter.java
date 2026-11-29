package com.freshcart.gateway.filter;

import com.freshcart.gateway.config.JwtUtil;
import io.jsonwebtoken.Claims;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

@Component
public class JwtAuthenticationFilter implements GlobalFilter, Ordered {

    private static final Logger log = LoggerFactory.getLogger(JwtAuthenticationFilter.class);

    private final JwtUtil jwtUtil;

    public JwtAuthenticationFilter(JwtUtil jwtUtil) {
        this.jwtUtil = jwtUtil;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, org.springframework.cloud.gateway.filter.GatewayFilterChain chain) {
        String path = exchange.getRequest().getURI().getPath();
        HttpMethod method = exchange.getRequest().getMethod();

        // OPTIONS (CORS preflight) is always permitted.
        if (HttpMethod.OPTIONS.equals(method)) {
            return chain.filter(exchange);
        }

        // Public routes: authentication endpoints and product browsing.
        if (isPublic(path, method)) {
            return chain.filter(exchange);
        }

        String authHeader = exchange.getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return unauthorized(exchange, "Missing or malformed Authorization header");
        }

        final String token = authHeader.substring(7);
        try {
            Claims claims = jwtUtil.extractAllClaims(token);
            String email = claims.getSubject();
            String role = claims.get("role", String.class);
            Number userId = claims.get("userId", Number.class);

            if (!isAuthorized(path, method, role)) {
                exchange.getResponse().setStatusCode(HttpStatus.FORBIDDEN);
                return exchange.getResponse().setComplete();
            }

            ServerWebExchange mutated = exchange.mutate()
                    .request(r -> r.header("X-User-Email", email)
                            .header("X-User-Role", role == null ? "CUSTOMER" : role)
                            .header("X-User-Id", userId == null ? "" : String.valueOf(userId.longValue())))
                    .build();

            return chain.filter(mutated);
        } catch (Exception e) {
            log.warn("Invalid JWT: {}", e.getMessage());
            return unauthorized(exchange, "Invalid or expired token");
        }
    }

    private boolean isPublic(String path, HttpMethod method) {
        if (path.startsWith("/api/auth")) {
            return true;
        }
        if (HttpMethod.GET.equals(method) && path.startsWith("/api/products")) {
            return true;
        }
        if (path.startsWith("/api/actuator") || path.equals("/actuator/health")) {
            return true;
        }
        return false;
    }

    /**
     * Centralized role-based authorization (RBAC) at the edge.
     * ADMIN -> user & product management; ADMIN/STORE_MANAGER -> inventory;
     * CUSTOMER/ADMIN/STORE_MANAGER -> cart & own orders; ADMIN -> all orders & status changes.
     */
    private boolean isAuthorized(String path, HttpMethod method, String role) {
        String r = role == null ? "" : role;

        if (path.startsWith("/api/users")) {
            return "ADMIN".equals(r);
        }
        if (path.startsWith("/api/products") && !HttpMethod.GET.equals(method)) {
            return "ADMIN".equals(r);
        }
        if (path.startsWith("/api/inventory")) {
            return "ADMIN".equals(r) || "STORE_MANAGER".equals(r);
        }
        // Order management: ADMIN can touch any order; others only their own
        if (path.startsWith("/api/orders")) {
            if ("ADMIN".equals(r)) return true;
            // GET /api/orders (all orders) is ADMIN-only
            if (path.equals("/api/orders") && HttpMethod.GET.equals(method)) {
                return "ADMIN".equals(r);
            }
            // PUT /api/orders/{id}/status is ADMIN-only
            if (path.matches("/api/orders/.+/status") && HttpMethod.PUT.equals(method)) {
                return "ADMIN".equals(r);
            }
            // Authenticated users can place/cancel/pay/track their own orders
            return !r.isEmpty();
        }
        return !r.isEmpty(); // cart & other authenticated routes require login
    }

    private Mono<Void> unauthorized(ServerWebExchange exchange, String message) {
        log.warn("Unauthorized request to {}: {}", exchange.getRequest().getURI().getPath(), message);
        exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
        return exchange.getResponse().setComplete();
    }

    @Override
    public int getOrder() {
        return -100;
    }
}