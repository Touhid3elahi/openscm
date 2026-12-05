package com.openscm.invoice;

class InvalidInvoiceStateException extends RuntimeException {

    private final String code;

    InvalidInvoiceStateException(String message, String code) {
        super(message);
        this.code = code;
    }

    String getCode() {
        return code;
    }
}
