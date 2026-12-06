package com.openscm.edi;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

@RestControllerAdvice(assignableTypes = EdiInboundController.class)
class EdiExceptionHandler {

    @ExceptionHandler(MissingServletRequestPartException.class)
    ResponseEntity<ProblemDetail> handleMissingPart(MissingServletRequestPartException ex) {
        return EdiInboundController.problem(HttpStatus.BAD_REQUEST, "EDI_EMPTY_FILE",
                "Multipart part 'file' is required", 0, List.of());
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ResponseEntity<ProblemDetail> handleTooLarge(MaxUploadSizeExceededException ex) {
        return EdiInboundController.problem(HttpStatus.PAYLOAD_TOO_LARGE, "EDI_FILE_TOO_LARGE",
                "The EDI file is too large", 0, List.of());
    }
}
