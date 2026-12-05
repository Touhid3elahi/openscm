package com.openscm.invoice;

import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/invoices")
class InvoiceController {

    private final InvoiceService service;

    InvoiceController(InvoiceService service) {
        this.service = service;
    }

    record InvoiceLineRequest(
            @Positive int poLineNo,
            @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 14, fraction = 4) BigDecimal quantity,
            @NotNull @DecimalMin("0") @Digits(integer = 15, fraction = 4) BigDecimal unitPrice) {
    }

    record CreateInvoiceRequest(
            @NotBlank @Size(max = 40) String invoiceNo,
            @NotBlank @Size(max = 20) String supplierCode,
            @NotBlank @Size(max = 30) String poNo,
            @NotNull LocalDate invoiceDate,
            @NotBlank @Size(min = 3, max = 3) String currency,
            @NotEmpty @Valid List<InvoiceLineRequest> lines) {
    }

    /** {@code version} is optional; when present it must equal the invoice's current version. */
    record InvoiceActionRequest(Integer version) {
    }

    record ReleaseHoldRequest(Integer version, @NotBlank @Size(max = 500) String comment) {
    }

    @PostMapping
    ResponseEntity<InvoiceDetail> create(@Valid @RequestBody CreateInvoiceRequest request) {
        InvoiceDetail created = service.create(new InvoiceService.CreateInput(
                request.invoiceNo(),
                request.supplierCode(),
                request.poNo(),
                request.invoiceDate(),
                request.currency(),
                request.lines().stream()
                        .map(l -> new InvoiceService.LineInput(l.poLineNo(), l.quantity(), l.unitPrice()))
                        .toList()));
        return ResponseEntity.created(URI.create("/api/invoices/" + created.id())).body(created);
    }

    @GetMapping
    InvoicePage list(
            @RequestParam(required = false) String poNo,
            @RequestParam(required = false) InvoiceStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return service.list(poNo, status, page, size);
    }

    @GetMapping("/{id}")
    ResponseEntity<InvoiceDetail> get(@PathVariable long id) {
        return ResponseEntity.of(service.get(id));
    }

    @GetMapping("/orders/{poNo}/billing")
    ResponseEntity<BillingProgress> billing(@PathVariable String poNo) {
        return ResponseEntity.of(service.billing(poNo));
    }

    @PostMapping("/{id}/rematch")
    ResponseEntity<InvoiceDetail> rematch(
            @PathVariable long id, @RequestBody(required = false) InvoiceActionRequest request) {
        return ResponseEntity.of(service.rematch(id, versionOf(request)));
    }

    @PostMapping("/{id}/approve-payment")
    ResponseEntity<InvoiceDetail> approvePayment(
            @PathVariable long id, @RequestBody(required = false) InvoiceActionRequest request) {
        return ResponseEntity.of(service.approvePayment(id, versionOf(request)));
    }

    @PostMapping("/{id}/release-hold")
    ResponseEntity<InvoiceDetail> releaseHold(@PathVariable long id, @Valid @RequestBody ReleaseHoldRequest request) {
        return ResponseEntity.of(service.releaseHold(id, request.version(), request.comment()));
    }

    @PostMapping("/{id}/reject")
    ResponseEntity<InvoiceDetail> reject(@PathVariable long id, @Valid @RequestBody ReleaseHoldRequest request) {
        return ResponseEntity.of(service.reject(id, request.version(), request.comment()));
    }

    private static Integer versionOf(InvoiceActionRequest request) {
        return request == null ? null : request.version();
    }
}
