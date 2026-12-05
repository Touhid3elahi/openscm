package com.openscm.invoice;

import java.util.Map;

class InvoiceValidationException extends RuntimeException {

    private final Map<String, String> fieldErrors;

    InvoiceValidationException(String message, Map<String, String> fieldErrors) {
        super(message);
        this.fieldErrors = fieldErrors;
    }

    Map<String, String> getFieldErrors() {
        return fieldErrors;
    }
}
