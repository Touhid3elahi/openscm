package com.openscm.purchasing;

/** Thrown when a supplier (portal) user tries to change a purchase order; suppliers have read-only access. */
class SupplierAccessDeniedException extends RuntimeException {

    static final String CODE = "SUPPLIER_FORBIDDEN";

    SupplierAccessDeniedException(String message) {
        super(message);
    }
}
