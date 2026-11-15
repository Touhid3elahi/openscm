package com.openscm.purchasing;

import java.util.Map;

class PurchaseOrderValidationException extends RuntimeException {

    private final Map<String, String> fieldErrors;

    PurchaseOrderValidationException(String message, Map<String, String> fieldErrors) {
        super(message);
        this.fieldErrors = fieldErrors;
    }

    Map<String, String> getFieldErrors() {
        return fieldErrors;
    }
}
