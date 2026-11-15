package com.openscm.masterdata;

class DuplicateCodeException extends RuntimeException {

    private final String code;

    DuplicateCodeException(String code) {
        super("Duplicate code: " + code);
        this.code = code;
    }

    String getCode() {
        return code;
    }
}
