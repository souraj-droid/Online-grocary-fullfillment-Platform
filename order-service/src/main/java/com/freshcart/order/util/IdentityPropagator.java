package com.freshcart.order.util;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

public final class IdentityPropagator {

    private IdentityPropagator() {
    }

    /**
     * Copies the authenticated identity headers (set by the API Gateway from the
     * validated JWT) onto an outbound request so downstream services can enforce
     * authorization as well (trust propagation).
     */
    public static void propagate(HttpHeaders headers) {
        ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attrs == null || attrs.getRequest() == null) {
            return;
        }
        HttpServletRequest req = attrs.getRequest();
        String role = req.getHeader("X-User-Role");
        String userId = req.getHeader("X-User-Id");
        if (role != null && !role.isBlank()) {
            headers.set("X-User-Role", role);
        }
        if (userId != null && !userId.isBlank()) {
            headers.set("X-User-Id", userId);
        }
    }
}