package com.openscm.receiving;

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
@RequestMapping("/api/receiving")
class GoodsReceiptController {

    private final GoodsReceiptService service;
    private final ExpectedReceiptService expectedReceipts;

    GoodsReceiptController(GoodsReceiptService service, ExpectedReceiptService expectedReceipts) {
        this.service = service;
        this.expectedReceipts = expectedReceipts;
    }

    record GoodsReceiptLineRequest(
            @Positive int poLineNo,
            @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 14, fraction = 4) BigDecimal receivedQty) {
    }

    record CreateGoodsReceiptRequest(
            @NotBlank @Size(max = 30) String poNo,
            @NotNull LocalDate receivedDate,
            @Size(max = 500) String remarks,
            @NotEmpty @Valid List<GoodsReceiptLineRequest> lines,
            Long expectedReceiptId) {
    }

    @PostMapping("/receipts")
    ResponseEntity<GoodsReceiptDetail> create(@Valid @RequestBody CreateGoodsReceiptRequest request) {
        GoodsReceiptDetail created = service.post(new GoodsReceiptService.PostInput(
                request.poNo(),
                request.receivedDate(),
                request.remarks(),
                request.lines().stream()
                        .map(l -> new GoodsReceiptService.LineInput(l.poLineNo(), l.receivedQty()))
                        .toList(),
                request.expectedReceiptId()));
        return ResponseEntity.created(URI.create("/api/receiving/receipts/" + created.grNo())).body(created);
    }

    @GetMapping("/receipts")
    GoodsReceiptPage list(
            @RequestParam(required = false) String poNo,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return service.list(poNo, page, size);
    }

    @GetMapping("/receipts/{grNo}")
    ResponseEntity<GoodsReceiptDetail> get(@PathVariable String grNo) {
        return ResponseEntity.of(service.get(grNo));
    }

    /** Expected receipts created from inbound ASNs (newest first, at most 50). */
    @GetMapping("/expected-receipts")
    List<ExpectedReceiptDetail> expectedReceipts(
            @RequestParam(required = false) String poNo,
            @RequestParam(required = false) String status) {
        return expectedReceipts.list(poNo, status);
    }

    @GetMapping("/expected-receipts/{id}")
    ResponseEntity<ExpectedReceiptDetail> expectedReceipt(@PathVariable long id) {
        return ResponseEntity.of(expectedReceipts.get(id));
    }

    @GetMapping("/orders/{poNo}/progress")
    ResponseEntity<ReceiptProgress> progress(@PathVariable String poNo) {
        return ResponseEntity.of(service.progress(poNo));
    }
}
