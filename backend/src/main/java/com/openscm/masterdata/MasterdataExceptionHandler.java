package com.openscm.masterdata;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(assignableTypes = { ItemController.class, PlantController.class })
class MasterdataExceptionHandler {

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

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ValidationErrorResponse> handleUnreadable(HttpMessageNotReadableException ex) {
        return ResponseEntity.badRequest()
                .body(new ValidationErrorResponse("Invalid request body", Map.of("body", "Malformed JSON or invalid enum value")));
    }

    @ExceptionHandler(DuplicateCodeException.class)
    ResponseEntity<ConflictErrorResponse> handleDuplicateCode(DuplicateCodeException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ConflictErrorResponse(ex.getMessage(), ex.getCode()));
    }

    @ExceptionHandler(DuplicateKeyException.class)
    ResponseEntity<ConflictErrorResponse> handleDuplicateKey(DuplicateKeyException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ConflictErrorResponse("Duplicate code", null));
    }
}
