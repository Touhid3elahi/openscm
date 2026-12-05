package com.openscm.invoice;

/** Thrown when the creator of an invoice tries to release its hold or reject it. */
class SelfReleaseNotAllowedException extends RuntimeException {

    private final String code;

    SelfReleaseNotAllowedException(String message, String code) {
        super(message);
        this.code = code;
    }

    String getCode() {
        return code;
    }
}
