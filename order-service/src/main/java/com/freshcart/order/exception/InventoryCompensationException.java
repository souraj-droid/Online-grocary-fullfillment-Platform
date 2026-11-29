package com.freshcart.order.exception;

/**
 * Thrown when a compensation release of reserved inventory fails.
 * This indicates potential stock leakage that requires manual intervention.
 */
public class InventoryCompensationException extends RuntimeException {

    public InventoryCompensationException(String message) {
        super(message);
    }

    public InventoryCompensationException(String message, Throwable cause) {
        super(message, cause);
    }
}
