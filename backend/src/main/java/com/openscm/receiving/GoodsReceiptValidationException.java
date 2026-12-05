package com.openscm.receiving;

import java.util.Map;

class GoodsReceiptValidationException extends RuntimeException {

    private final Map<String, String> fieldErrors;

    GoodsReceiptValidationException(String message, Map<String, String> fieldErrors) {
        super(message);
        this.fieldErrors = fieldErrors;
    }

    Map<String, String> getFieldErrors() {
        return fieldErrors;
    }
}