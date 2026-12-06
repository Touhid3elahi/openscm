package com.openscm.edi;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/edi/messages")
class EdiMessageController {

    private final EdiMessageService service;

    EdiMessageController(EdiMessageService service) {
        this.service = service;
    }

    @GetMapping
    EdiMessagePage list(
            @RequestParam(required = false) String poNo,
            @RequestParam(name = "type", required = false) String type,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return service.list(poNo, type, page, size);
    }

    @GetMapping("/{id}")
    ResponseEntity<EdiMessageDetail> detail(@PathVariable long id) {
        return ResponseEntity.of(service.detail(id));
    }

    /** Raw X12 text of one stored message, served as a file download. */
    @GetMapping(value = "/{id}/raw", produces = "text/plain;charset=UTF-8")
    ResponseEntity<String> raw(@PathVariable long id) {
        return service.find(id)
                .map(message -> ResponseEntity.ok()
                        .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                                .filename(fileName(message)).build().toString())
                        .contentType(MediaType.parseMediaType("text/plain;charset=UTF-8"))
                        .body(message.payload()))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    private static String fileName(EdiMessage message) {
        String reference = message.poNo() != null ? message.poNo() : "msg" + message.id();
        String control = message.controlNumber() != null ? message.controlNumber() : "nocontrol";
        return message.transactionSet() + "-" + reference + "-" + control + ".x12";
    }
}
