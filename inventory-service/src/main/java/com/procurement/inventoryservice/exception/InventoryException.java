package com.procurement.inventoryservice.exception;

/**
 * Domain/business rule failure for inventory operations.
 * Mapped to HTTP 400 by {@link InventoryExceptionHandler}.
 */
public class InventoryException extends RuntimeException {
    public InventoryException(String message) {
        super(message);
    }
}
