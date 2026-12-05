package com.openscm.receiving;

class InvalidReceiptStateException extends RuntimeException {

    private final String code;

    InvalidReceiptStateException(String message, String code) {
        super(message);
        this.code = code;
    }

    String getCode() {
        return code;
    }
}