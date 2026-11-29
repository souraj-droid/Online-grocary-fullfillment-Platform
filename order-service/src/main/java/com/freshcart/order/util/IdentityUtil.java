package com.freshcart.order.util;

public final class IdentityUtil {

    private IdentityUtil() {
    }

    public static Long resolve(String xUserId) {
        if (xUserId == null || xUserId.isBlank()) {
            return null;
        }
        try {
            return Long.parseLong(xUserId.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static Long resolve(String xUserId, Long pathValue) {
        Long resolved = resolve(xUserId);
        return resolved != null ? resolved : pathValue;
    }
}