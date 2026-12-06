package com.openscm.reporting;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice(assignableTypes = ReportController.class)
class ReportingExceptionHandler {

    @ExceptionHandler(InvalidReportRangeException.class)
    ProblemDetail handleInvalidRange(InvalidReportRangeException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
        problem.setTitle("Invalid Report Range");
        problem.setProperty("code", "INVALID_DATE_RANGE");
        return problem;
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ProblemDetail handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
                "Invalid value for parameter '" + ex.getName() + "' (expected yyyy-MM-dd)");
        problem.setTitle("Invalid Parameter");
        problem.setProperty("code", "INVALID_PARAMETER");
        return problem;
    }
}
