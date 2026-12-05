package com.openscm.invoice;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice(assignableTypes = InvoiceController.class)
class InvoiceExceptionHandler {

    record ValidationErrorResponse(String error, Map<String, String> fieldErrors) {
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ValidationErrorResponse> handleValidation(MethodArgumentNotValidException ex) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        for (FieldError fieldError : ex.getBindingResult().getFieldErrors()) {
            fieldErrors.putIfAbsent(fieldError.getField(), fieldError.getDefaultMessage());
        }
        return ResponseEntity.badRequest().body(new ValidationErrorResponse("Validation failed", fieldErrors));
    }

    @ExceptionHandler(InvoiceValidationException.class)
    ResponseEntity<ValidationErrorResponse> handleDomainValidation(InvoiceValidationException ex) {
        return ResponseEntity.badRequest().body(new ValidationErrorResponse(ex.getMessage(), ex.getFieldErrors()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ValidationErrorResponse> handleUnreadable(HttpMessageNotReadableException ex) {
        return ResponseEntity.badRequest()
                .body(new ValidationErrorResponse("Invalid request body", Map.of("body", "Malformed JSON or invalid value")));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<ValidationErrorResponse> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        return ResponseEntity.badRequest()
                .body(new ValidationErrorResponse("Invalid parameter", Map.of(ex.getName(), "Invalid parameter value")));
    }

    @ExceptionHandler(InvalidInvoiceStateException.class)
    ProblemDetail handleInvalidState(InvalidInvoiceStateException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
        problem.setTitle("Invoice Conflict");
        problem.setProperty("code", ex.getCode());
        return problem;
    }

    @ExceptionHandler(SelfReleaseNotAllowedException.class)
    ProblemDetail handleSelfRelease(SelfReleaseNotAllowedException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, ex.getMessage());
        problem.setTitle("Invoice Hold Release Forbidden");
        problem.setProperty("code", ex.getCode());
        return problem;
    }
}
