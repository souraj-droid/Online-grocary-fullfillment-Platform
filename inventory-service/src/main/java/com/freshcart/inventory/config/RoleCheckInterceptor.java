package com.freshcart.inventory.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class RoleCheckInterceptor implements HandlerInterceptor {

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (HttpMethod.OPTIONS.matches(request.getMethod())) {
            return true;
        }
        String role = request.getHeader("X-User-Role");
        String uri = request.getRequestURI();

        // Internal saga endpoints consumed by ORDER-SERVICE carry the propagated
        // identity (validated at the gateway); a blank role means the caller is
        // unauthenticated, so deny.
        if (HttpMethod.POST.matches(request.getMethod())
                && (uri.endsWith("/inventory/reserve")
                    || uri.endsWith("/inventory/release")
                    || uri.endsWith("/inventory/confirm"))) {
            if (role == null || role.isBlank()) {
                response.setStatus(HttpStatus.FORBIDDEN.value());
                return false;
            }
            return true;
        }

        // All inventory management operations are restricted to manager/admin.
        if (!"ADMIN".equals(role) && !"STORE_MANAGER".equals(role)) {
            response.setStatus(HttpStatus.FORBIDDEN.value());
            return false;
        }
        return true;
    }
}