package com.openscm.purchasing;

/** Thrown when the current user tries to approve or reject a Purchase Order they created. */
class SelfApprovalNotAllowedException extends RuntimeException {

    private final String code;

    SelfApprovalNotAllowedException(String message, String code) {
        super(message);
        this.code = code;
    }

    String getCode() {
        return code;
    }
}
