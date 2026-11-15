package com.openscm.purchasing;

class InvalidPurchaseOrderStateException extends RuntimeException {

    private final String code;

    InvalidPurchaseOrderStateException(String message, String code) {
        super(message);
        this.code = code;
    }

    String getCode() {
        return code;
    }
}
