package com.openscm.purchasing;

import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;

import com.openscm.identity.CurrentUserProvider;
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
    private final CurrentUserProvider currentUserProvider;

    PurchaseOrderController(PurchaseOrderService service, CurrentUserProvider currentUserProvider) {
        this.service = service;
        this.currentUserProvider = currentUserProvider;
    }

    /** Supplier users only read their own orders; every change is reserved to internal users. */
    private void requireInternalUser() {
        if (currentUserProvider.currentSupplierCode().isPresent()) {
            throw new SupplierAccessDeniedException("Supplier users cannot change purchase orders");
        }
    }

    record PurchaseOrderLineRequest(
            @NotBlank @Size(max = 20) String itemCode,
            @NotNull @DecimalMin("0.0001") BigDecimal quantity,
            @NotNull @DecimalMin("0") BigDecimal unitPrice,
            LocalDate deliveryDate) {
    }

    record CreatePurchaseOrderRequest(
            @NotBlank @Size(max = 20) String supplierCode,
            @NotBlank @Size(max = 20) String plantCode,
            @NotNull LocalDate orderDate,
            LocalDate requestedDeliveryDate,
            @Size(max = 500) String remarks,
            @Size(max = 3) String currency,
            @NotEmpty @Valid List<PurchaseOrderLineRequest> lines) {
    }

    record UpdatePurchaseOrderRequest(
            @NotNull Integer version,
            @NotBlank @Size(max = 20) String supplierCode,
            @NotBlank @Size(max = 20) String plantCode,
            @NotNull LocalDate orderDate,
            LocalDate requestedDeliveryDate,
            @Size(max = 500) String remarks,
            @Size(max = 3) String currency,
            @NotEmpty @Valid List<PurchaseOrderLineRequest> lines) {
    }

    record SubmitPurchaseOrderRequest(@NotNull Integer version) {
    }

    record ApprovePurchaseOrderRequest(@NotNull Integer version, @Size(max = 500) String comment) {
    }

    record RejectPurchaseOrderRequest(
            @NotNull Integer version,
            @NotBlank @Size(max = 500) String comment) {
    }

    record ReopenPurchaseOrderRequest(@NotNull Integer version) {
    }

    @PostMapping
    ResponseEntity<PurchaseOrderDetail> create(@Valid @RequestBody CreatePurchaseOrderRequest request) {
        requireInternalUser();
        PurchaseOrderDetail created = service.create(toSaveInput(
                request.supplierCode(),
                request.plantCode(),
                request.orderDate(),
                request.requestedDeliveryDate(),
                request.remarks(),
                request.currency(),
                request.lines()));
        return ResponseEntity.created(URI.create("/api/purchasing/orders/" + created.poNo())).body(created);
    }

    @PutMapping("/{poNo}")
    ResponseEntity<PurchaseOrderDetail> update(
            @PathVariable String poNo,
            @Valid @RequestBody UpdatePurchaseOrderRequest request) {
        requireInternalUser();
        return ResponseEntity.of(service.update(
                poNo,
                request.version(),
                toSaveInput(
                        request.supplierCode(),
                        request.plantCode(),
                        request.orderDate(),
                        request.requestedDeliveryDate(),
                        request.remarks(),
                        request.currency(),
                        request.lines())));
    }

    @PostMapping("/{poNo}/submit")
    ResponseEntity<PurchaseOrderDetail> submit(
            @PathVariable String poNo,
            @Valid @RequestBody SubmitPurchaseOrderRequest request) {
        requireInternalUser();
        return ResponseEntity.of(service.submit(poNo, request.version()));
    }

    @PostMapping("/{poNo}/approve")
    ResponseEntity<PurchaseOrderDetail> approve(
            @PathVariable String poNo,
            @Valid @RequestBody ApprovePurchaseOrderRequest request) {
        requireInternalUser();
        return ResponseEntity.of(service.approve(poNo, request.version(), request.comment()));
    }

    @PostMapping("/{poNo}/reject")
    ResponseEntity<PurchaseOrderDetail> reject(
            @PathVariable String poNo,
            @Valid @RequestBody RejectPurchaseOrderRequest request) {
        requireInternalUser();
        return ResponseEntity.of(service.reject(poNo, request.version(), request.comment()));
    }

    @PostMapping("/{poNo}/reopen")
    ResponseEntity<PurchaseOrderDetail> reopen(
            @PathVariable String poNo,
            @Valid @RequestBody ReopenPurchaseOrderRequest request) {
        requireInternalUser();
        return ResponseEntity.of(service.reopen(poNo, request.version()));
    }

    @GetMapping
    PurchaseOrderPage list(
            @RequestParam(required = false) String supplierCode,
            @RequestParam(required = false) PurchaseOrderStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate orderDateFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate orderDateTo,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        // A supplier user always sees only its own supplier's orders, whatever filter it sends.
        String supplierScope = currentUserProvider.currentSupplierCode().orElse(supplierCode);
        return service.list(supplierScope, status, orderDateFrom, orderDateTo, page, size);
    }

    @GetMapping("/{poNo}")
    ResponseEntity<PurchaseOrderDetail> get(@PathVariable String poNo) {
        // Another supplier's order is reported as not found, so its existence is not disclosed.
        return ResponseEntity.of(service.get(poNo).filter(po -> currentUserProvider.currentSupplierCode()
                .map(code -> code.equals(po.supplierCode()))
                .orElse(true)));
    }

    private static PurchaseOrderService.SaveInput toSaveInput(
            String supplierCode,
            String plantCode,
            LocalDate orderDate,
            LocalDate requestedDeliveryDate,
            String remarks,
            String currency,
            List<PurchaseOrderLineRequest> lineRequests) {
        List<PurchaseOrderService.LineInput> lines = lineRequests.stream()
                .map(l -> new PurchaseOrderService.LineInput(
                        l.itemCode(), l.quantity(), l.unitPrice(), l.deliveryDate()))
                .toList();
        return new PurchaseOrderService.SaveInput(
                supplierCode,
                plantCode,
                orderDate,
                requestedDeliveryDate,
                remarks,
                currency,
                lines);
    }
}
