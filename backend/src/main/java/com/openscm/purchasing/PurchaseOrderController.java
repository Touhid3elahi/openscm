package com.openscm.purchasing;

import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/purchasing/orders")
class PurchaseOrderController {

    private final PurchaseOrderService service;

    PurchaseOrderController(PurchaseOrderService service) {
        this.service = service;
    }

    record PurchaseOrderLineRequest(
            @NotBlank @Size(max = 20) String itemCode,
            @NotNull @DecimalMin("0.0001") BigDecimal quantity,
            @NotNull @DecimalMin("0") BigDecimal unitPrice,
            LocalDate deliveryDate) {
    }

    record SavePurchaseOrderRequest(
            @NotBlank @Size(max = 20) String supplierCode,
            @NotBlank @Size(max = 20) String plantCode,
            @NotNull LocalDate orderDate,
            @Size(max = 3) String currency,
            @NotEmpty @Valid List<PurchaseOrderLineRequest> lines) {
    }

    @PostMapping
    ResponseEntity<PurchaseOrderDetail> create(@Valid @RequestBody SavePurchaseOrderRequest request) {
        PurchaseOrderDetail created = service.create(toSaveInput(request));
        return ResponseEntity.created(URI.create("/api/purchasing/orders/" + created.poNo())).body(created);
    }

    @PutMapping("/{poNo}")
    ResponseEntity<PurchaseOrderDetail> update(
            @PathVariable String poNo,
            @Valid @RequestBody SavePurchaseOrderRequest request) {
        return ResponseEntity.of(service.update(poNo, toSaveInput(request)));
    }

    @PostMapping("/{poNo}/submit")
    ResponseEntity<PurchaseOrderDetail> submit(@PathVariable String poNo) {
        return ResponseEntity.of(service.submit(poNo));
    }

    @GetMapping
    PurchaseOrderPage list(
            @RequestParam(required = false) String supplierCode,
            @RequestParam(required = false) PurchaseOrderStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate orderDateFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate orderDateTo,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return service.list(supplierCode, status, orderDateFrom, orderDateTo, page, size);
    }

    @GetMapping("/{poNo}")
    ResponseEntity<PurchaseOrderDetail> get(@PathVariable String poNo) {
        return ResponseEntity.of(service.get(poNo));
    }

    private static PurchaseOrderService.SaveInput toSaveInput(SavePurchaseOrderRequest request) {
        List<PurchaseOrderService.LineInput> lines = request.lines().stream()
                .map(l -> new PurchaseOrderService.LineInput(
                        l.itemCode(), l.quantity(), l.unitPrice(), l.deliveryDate()))
                .toList();
        return new PurchaseOrderService.SaveInput(
                request.supplierCode(),
                request.plantCode(),
                request.orderDate(),
                request.currency(),
                lines);
    }
}
