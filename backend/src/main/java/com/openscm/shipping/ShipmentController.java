package com.openscm.shipping;

import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/shipping")
class ShipmentController {

    private final ShipmentService service;
    private final LabelService labels;

    ShipmentController(ShipmentService service, LabelService labels) {
        this.service = service;
        this.labels = labels;
    }

    record LineRequest(
            @Positive int poLineNo,
            @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 14, fraction = 4) BigDecimal qty) {
    }

    record PackageRequest(
            @NotNull PackageType type,
            Integer parentIndex,
            @Valid @Size(max = 25) List<LineRequest> lines) {
    }

    record CreateShipmentRequest(
            @NotBlank @Size(max = 30) String poNo,
            @NotNull LocalDate shipDate,
            @Size(max = 100) String carrier,
            @Size(max = 100) String trackingNo,
            LocalDate eta,
            @Valid @Size(max = ShipmentService.MAX_PACKAGES) List<PackageRequest> packages) {
    }

    record UpdateShipmentRequest(
            @NotNull Integer version,
            @NotNull LocalDate shipDate,
            @Size(max = 100) String carrier,
            @Size(max = 100) String trackingNo,
            LocalDate eta) {
    }

    record AddPackageRequest(
            @NotNull Integer version,
            @NotNull PackageType type,
            Long parentPackageId,
            @Valid @Size(max = 25) List<LineRequest> lines) {
    }

    record VersionRequest(@NotNull Integer version) {
    }

    @PostMapping("/shipments")
    ResponseEntity<ShipmentDetail> create(@Valid @RequestBody CreateShipmentRequest request) {
        List<ShipmentService.PackageInput> packages = request.packages() == null ? List.of()
                : request.packages().stream()
                        .map(p -> new ShipmentService.PackageInput(p.type(), p.parentIndex(), null, lines(p.lines())))
                        .toList();
        ShipmentDetail created = service.create(request.poNo(), new ShipmentService.HeaderInput(
                request.shipDate(), request.carrier(), request.trackingNo(), request.eta()), packages);
        return ResponseEntity.created(URI.create("/api/shipping/shipments/" + created.id())).body(created);
    }

    @PutMapping("/shipments/{id}")
    ResponseEntity<ShipmentDetail> update(@PathVariable long id, @Valid @RequestBody UpdateShipmentRequest request) {
        return ResponseEntity.of(service.updateHeader(id, request.version(), new ShipmentService.HeaderInput(
                request.shipDate(), request.carrier(), request.trackingNo(), request.eta())));
    }

    @PostMapping("/shipments/{id}/packages")
    ResponseEntity<ShipmentDetail> addPackage(@PathVariable long id, @Valid @RequestBody AddPackageRequest request) {
        return ResponseEntity.of(service.addPackage(id, request.version(), new ShipmentService.PackageInput(
                request.type(), null, request.parentPackageId(), lines(request.lines()))));
    }

    @DeleteMapping("/shipments/{id}/packages/{packageId}")
    ResponseEntity<ShipmentDetail> removePackage(
            @PathVariable long id, @PathVariable long packageId, @RequestParam int version) {
        return ResponseEntity.of(service.removePackage(id, packageId, version));
    }

    @PostMapping("/shipments/{id}/confirm")
    ResponseEntity<ShipmentDetail> confirm(@PathVariable long id, @Valid @RequestBody VersionRequest request) {
        return ResponseEntity.of(service.confirm(id, request.version()));
    }

    @PostMapping("/shipments/{id}/cancel")
    ResponseEntity<ShipmentDetail> cancel(@PathVariable long id, @Valid @RequestBody VersionRequest request) {
        return ResponseEntity.of(service.cancel(id, request.version()));
    }

    @GetMapping("/shipments")
    ShipmentPage list(
            @RequestParam(required = false) String poNo,
            @RequestParam(required = false) ShipmentStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return service.list(poNo, status, page, size);
    }

    @GetMapping("/shipments/{id}")
    ResponseEntity<ShipmentDetail> get(@PathVariable long id) {
        return ResponseEntity.of(service.get(id));
    }

    /** Remaining quantity per PO line for the new-shipment form. */
    @GetMapping("/orders/{poNo}/shippable")
    ResponseEntity<ShippableOrder> shippable(@PathVariable String poNo) {
        return ResponseEntity.of(service.shippable(poNo));
    }

    /** First call prints, every further call is a reissue (print count + LabelReissued audit). */
    @GetMapping("/packages/{packageId}/label.pdf")
    ResponseEntity<byte[]> packageLabel(@PathVariable long packageId) {
        return labels.packageLabel(packageId)
                .map(pdf -> pdf(pdf, "label-" + packageId + ".pdf"))
                .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/shipments/{id}/labels.pdf")
    ResponseEntity<byte[]> shipmentLabels(@PathVariable long id) {
        return labels.shipmentLabels(id)
                .map(pdf -> pdf(pdf, "labels-shipment-" + id + ".pdf"))
                .orElse(ResponseEntity.notFound().build());
    }

    private static ResponseEntity<byte[]> pdf(byte[] body, String filename) {
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline().filename(filename).build().toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(body);
    }

    private static List<ShipmentService.LineInput> lines(List<LineRequest> lines) {
        return lines == null ? List.of()
                : lines.stream().map(l -> new ShipmentService.LineInput(l.poLineNo(), l.qty())).toList();
    }
}
