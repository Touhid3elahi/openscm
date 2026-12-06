package com.openscm.purchasing;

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

@RestControllerAdvice(assignableTypes = PurchaseOrderController.class)
class PurchasingExceptionHandler {

    record ValidationErrorResponse(String error, Map<String, String> fieldErrors) {
    }

    record ConflictErrorResponse(String error, String code) {
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ValidationErrorResponse> handleValidation(MethodArgumentNotValidException ex) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        for (FieldError fieldError : ex.getBindingResult().getFieldErrors()) {
            fieldErrors.putIfAbsent(fieldError.getField(), fieldError.getDefaultMessage());
        }
        return ResponseEntity.badRequest().body(new ValidationErrorResponse("Validation failed", fieldErrors));
    }

    @ExceptionHandler(PurchaseOrderValidationException.class)
    ResponseEntity<ValidationErrorResponse> handleDomainValidation(PurchaseOrderValidationException ex) {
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

    @ExceptionHandler(InvalidPurchaseOrderStateException.class)
    ProblemDetail handleInvalidState(InvalidPurchaseOrderStateException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
        problem.setTitle("Purchase Order Conflict");
        problem.setProperty("code", ex.getCode());
        return problem;
    }

    @ExceptionHandler(SupplierAccessDeniedException.class)
    ProblemDetail handleSupplierAccess(SupplierAccessDeniedException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, ex.getMessage());
        problem.setTitle("Purchase Order Change Forbidden");
        problem.setProperty("code", SupplierAccessDeniedException.CODE);
        return problem;
    }

    @ExceptionHandler(SelfApprovalNotAllowedException.class)
    ProblemDetail handleSelfApproval(SelfApprovalNotAllowedException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, ex.getMessage());
        problem.setTitle("Purchase Order Approval Forbidden");
        problem.setProperty("code", ex.getCode());
        return problem;
    }
}
