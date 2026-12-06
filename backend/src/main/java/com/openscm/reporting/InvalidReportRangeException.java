package com.openscm.reporting;

/** The requested report range is invalid (from after to, or longer than allowed). */
class InvalidReportRangeException extends RuntimeException {

    InvalidReportRangeException(String message) {
        super(message);
    }
}
