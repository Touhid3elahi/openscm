package com.openscm.edi;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Inbound EDI endpoint: the X12 file is the request body (text/plain) or a multipart part named {@code file}.
 * Routed by ST01: 810 goes to the invoice reader, everything else to the 856 reader (which reports a wrong ST01).
 */
@RestController
@RequestMapping("/api/edi/inbound")
class EdiInboundController {

    static final int MAX_BYTES = 1_000_000;

    /** {@code shipmentId} is set for an 856, {@code invoiceNo} for an 810. */
    record AcceptedResponse(long messageId, String status, String transactionSet, String poNo, String shipmentId,
                            String invoiceNo, int lineCount) {
    }

    private final EdiInboundService service;

    EdiInboundController(EdiInboundService service) {
        this.service = service;
    }

    @PostMapping(consumes = MediaType.TEXT_PLAIN_VALUE)
    ResponseEntity<?> uploadText(@RequestBody byte[] body) {
        return process(body);
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ResponseEntity<?> uploadFile(@RequestParam("file") MultipartFile file) throws IOException {
        return process(file.getBytes());
    }

    private ResponseEntity<?> process(byte[] bytes) {
        if (bytes.length == 0 || new String(bytes, StandardCharsets.UTF_8).isBlank()) {
            return problem(HttpStatus.BAD_REQUEST, "EDI_EMPTY_FILE", "The EDI file is empty", 0, List.of());
        }
        if (bytes.length > MAX_BYTES) {
            return problem(HttpStatus.PAYLOAD_TOO_LARGE, "EDI_FILE_TOO_LARGE",
                    "The EDI file is larger than " + MAX_BYTES + " bytes", 0, List.of());
        }
        String text = new String(bytes, StandardCharsets.UTF_8);
        boolean invoice = X12InvoiceReader.TRANSACTION_SET.equals(X12Envelope.transactionSetId(text));
        EdiInboundService.Result result = invoice ? service.receive810(text) : service.receive856(text);
        String document = invoice ? "invoice" : "ASN";
        return switch (result.outcome()) {
            case ACCEPTED -> ResponseEntity.accepted()
                    .location(URI.create("/api/edi/messages/" + result.messageId()))
                    .body(new AcceptedResponse(result.messageId(), EdiStatus.RECEIVED.name(), result.transactionSet(),
                            result.poNo(), result.shipmentId(), result.invoiceNo(), result.lineCount()));
            case REJECTED -> problem(HttpStatus.UNPROCESSABLE_ENTITY, "EDI_INVALID",
                    "The " + document + " was rejected", result.messageId(), result.errors());
            case CONFLICT -> problem(HttpStatus.CONFLICT, "EDI_CONFLICT",
                    "The " + document + " conflicts with the current state", result.messageId(), result.errors());
        };
    }

    static ResponseEntity<ProblemDetail> problem(
            HttpStatus status, String code, String detail, long messageId, List<String> errors) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle("EDI Inbound");
        problem.setProperty("code", code);
        if (messageId > 0) {
            problem.setProperty("messageId", messageId);
        }
        problem.setProperty("errors", errors);
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_PROBLEM_JSON).body(problem);
    }
}
