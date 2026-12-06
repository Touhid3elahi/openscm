package com.openscm.shipping;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

import com.openscm.events.ShipmentCancelled;
import com.openscm.events.ShipmentConfirmed;
import com.openscm.identity.CurrentUserProvider;
import com.openscm.purchasing.PurchaseOrderQuery;
import com.openscm.purchasing.PurchaseOrderSnapshot;
import com.openscm.purchasing.PurchaseOrderStatus;
import com.openscm.receiving.GoodsReceiptQuery;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Supplier ship confirmation: DRAFT shipments with packages (SINGLE / MIXED / MASTER), confirm and cancel.
 *
 * <p>Quantity rule per PO line: packed qty <= ordered - received - in transit, where in transit is the quantity on
 * other CONFIRMED shipments whose expected receipt no goods receipt has confirmed yet (once received, a shipment's
 * quantity is part of "received" and is not counted twice). Every write that checks quantities first takes the PO row
 * lock ({@link PurchaseOrderQuery#lockForShipment}), the same lock goods receipts and ASN intake take, so two
 * confirmations cannot both use the same remaining quantity.
 *
 * <p>Supplier users (see {@link CurrentUserProvider#currentSupplierCode()}) only see and change shipments of their own
 * supplier; anything else is reported as not found.
 */
@Service
@Transactional
class ShipmentService {

    /** Keeps the ShipmentConfirmed event inside event_publication.serialized_event (VARCHAR2(4000)). */
    static final int MAX_PO_LINES = 25;
    static final int MAX_PACKAGES = 200;

    private static final DateTimeFormatter SHIPMENT_DATE = DateTimeFormatter.BASIC_ISO_DATE;

    private final ShipmentMapper mapper;
    private final PurchaseOrderQuery purchaseOrders;
    private final GoodsReceiptQuery goodsReceipts;
    private final CurrentUserProvider currentUserProvider;
    private final ApplicationEventPublisher eventPublisher;

    ShipmentService(
            ShipmentMapper mapper,
            PurchaseOrderQuery purchaseOrders,
            GoodsReceiptQuery goodsReceipts,
            CurrentUserProvider currentUserProvider,
            ApplicationEventPublisher eventPublisher) {
        this.mapper = mapper;
        this.purchaseOrders = purchaseOrders;
        this.goodsReceipts = goodsReceipts;
        this.currentUserProvider = currentUserProvider;
        this.eventPublisher = eventPublisher;
    }

    record LineInput(int poLineNo, BigDecimal qty) {
    }

    /**
     * A package to add. In a create request {@code parentIndex} points to an earlier MASTER of the same request; when
     * adding to an existing draft {@code parentPackageId} points to an existing MASTER.
     */
    record PackageInput(PackageType type, Integer parentIndex, Long parentPackageId, List<LineInput> lines) {
    }

    record HeaderInput(LocalDate shipDate, String carrier, String trackingNo, LocalDate eta) {
    }

    // ---- commands ----

    ShipmentDetail create(String poNo, HeaderInput header, List<PackageInput> packages) {
        String normalizedPo = poNo.trim();
        PurchaseOrderSnapshot po = purchaseOrders.lockForShipment(normalizedPo)
                .filter(this::visible)
                .orElseThrow(() -> new ShipmentValidationException(List.of("Unknown purchase order: " + normalizedPo)));
        requireShippable(po);
        validateHeader(header);

        // Validate the requested packages as a whole before writing anything.
        List<Draft> drafts = new ArrayList<>();
        for (int i = 0; i < packages.size(); i++) {
            PackageInput p = packages.get(i);
            Integer parent = null;
            if (p.parentIndex() != null) {
                if (p.parentIndex() < 0 || p.parentIndex() >= i) {
                    throw new ShipmentValidationException(List.of(
                            "packages[" + i + "].parentIndex must point to an earlier MASTER package"));
                }
                parent = p.parentIndex();
            }
            drafts.add(new Draft(null, p.type(), parent == null ? null : -1L - parent, resolveLines(po, p.lines(), i)));
        }
        validateStructure(drafts, false);
        checkQuantities(po, drafts, null);

        String actor = currentUserProvider.currentUser();
        long id = mapper.nextShipmentId();
        String shipmentNo = String.format("SHP-%s-%04d", SHIPMENT_DATE.format(LocalDate.now()), mapper.nextShipmentNoSeq());
        mapper.insertShipment(id, shipmentNo, po.supplierCode(), po.poNo(), po.plantCode(), header.shipDate(),
                blankToNull(header.carrier()), blankToNull(header.trackingNo()), header.eta(), actor);

        List<Long> createdIds = new ArrayList<>();
        for (int i = 0; i < packages.size(); i++) {
            Integer parentIndex = packages.get(i).parentIndex();
            Long parentId = parentIndex == null ? null : createdIds.get(parentIndex);
            createdIds.add(insertPackage(id, drafts.get(i), parentId));
        }
        return detail(mapper.findById(id).orElseThrow());
    }

    Optional<ShipmentDetail> updateHeader(long id, int version, HeaderInput header) {
        Optional<Shipment> shipment = findVisible(id);
        if (shipment.isEmpty()) {
            return Optional.empty();
        }
        requireDraft(shipment.get());
        validateHeader(header);
        int updated = mapper.updateHeader(id, version, header.shipDate(), blankToNull(header.carrier()),
                blankToNull(header.trackingNo()), header.eta(), currentUserProvider.currentUser());
        requireUpdated(updated, shipment.get());
        return Optional.of(detail(mapper.findById(id).orElseThrow()));
    }

    Optional<ShipmentDetail> addPackage(long id, int version, PackageInput input) {
        Optional<Shipment> found = findVisible(id);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        PurchaseOrderSnapshot po = purchaseOrders.lockForShipment(found.get().poNo()).orElseThrow();
        Shipment shipment = mapper.findById(id).orElseThrow();
        requireDraft(shipment);
        requireShippable(po);

        List<Draft> drafts = existingDrafts(id);
        if (input.parentPackageId() != null && drafts.stream().noneMatch(d -> input.parentPackageId().equals(d.id))) {
            throw new ShipmentValidationException(List.of(
                    "Parent package " + input.parentPackageId() + " is not part of shipment " + shipment.shipmentNo()));
        }
        Draft added = new Draft(null, input.type(), input.parentPackageId(), resolveLines(po, input.lines(), 0));
        drafts.add(added);
        validateStructure(drafts, false);
        checkQuantities(po, drafts, null);

        requireUpdated(mapper.touchDraft(id, version, currentUserProvider.currentUser()), shipment);
        insertPackage(id, added, input.parentPackageId());
        return Optional.of(detail(mapper.findById(id).orElseThrow()));
    }

    /** Removes a package of a DRAFT shipment; packages inside a removed MASTER become top-level packages. */
    Optional<ShipmentDetail> removePackage(long id, long packageId, int version) {
        Optional<Shipment> shipment = findVisible(id);
        if (shipment.isEmpty()) {
            return Optional.empty();
        }
        requireDraft(shipment.get());
        ShipmentPackage pkg = mapper.findPackage(packageId).filter(p -> p.shipmentId() == id).orElse(null);
        if (pkg == null) {
            return Optional.empty();
        }
        requireUpdated(mapper.touchDraft(id, version, currentUserProvider.currentUser()), shipment.get());
        mapper.detachChildren(packageId);
        mapper.deletePackage(packageId);
        return Optional.of(detail(mapper.findById(id).orElseThrow()));
    }

    Optional<ShipmentDetail> confirm(long id, int version) {
        Optional<Shipment> found = findVisible(id);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        // PO lock first (same order as every other writer), then re-read the shipment under it.
        PurchaseOrderSnapshot po = purchaseOrders.lockForShipment(found.get().poNo()).orElseThrow();
        Shipment shipment = mapper.findById(id).orElseThrow();
        requireDraft(shipment);
        requireShippable(po);

        List<Draft> drafts = existingDrafts(id);
        validateStructure(drafts, true);
        checkQuantities(po, drafts, shipment.shipmentNo());

        String actor = currentUserProvider.currentUser();
        int updated = mapper.confirm(id, version, goodsReceipts.receiptCount(po.poNo()), actor);
        requireUpdated(updated, shipment);

        Map<Integer, BigDecimal> totals = new TreeMap<>();
        Map<Integer, String> items = new HashMap<>();
        for (Draft d : drafts) {
            for (ShipmentPackageLine l : d.lines) {
                totals.merge(l.poLineNo(), l.qty(), BigDecimal::add);
                items.put(l.poLineNo(), l.itemCode());
            }
        }
        List<ShipmentConfirmed.Line> lines = totals.entrySet().stream()
                .map(e -> new ShipmentConfirmed.Line(e.getKey(), items.get(e.getKey()), e.getValue()))
                .toList();
        eventPublisher.publishEvent(new ShipmentConfirmed(id, shipment.shipmentNo(), shipment.poNo(),
                shipment.supplierCode(), shipment.shipDate(), actor, Instant.now(), lines));
        return Optional.of(detail(mapper.findById(id).orElseThrow()));
    }

    /**
     * DRAFT -> CANCELLED at any time; CONFIRMED -> CANCELLED only while no goods receipt has been posted on the PO
     * since the confirmation (checked under the PO row lock, so a concurrent receipt cannot slip in between).
     */
    Optional<ShipmentDetail> cancel(long id, int version) {
        Optional<Shipment> found = findVisible(id);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        purchaseOrders.lockForShipment(found.get().poNo());
        Shipment shipment = mapper.findById(id).orElseThrow();
        if (shipment.status() == ShipmentStatus.CANCELLED) {
            throw new ShipmentStateException(
                    "Shipment " + shipment.shipmentNo() + " is already cancelled", ShipmentStateException.SHIPMENT_STATE);
        }
        if (shipment.status() == ShipmentStatus.CONFIRMED) {
            int receiptsAtConfirm = shipment.receiptsAtConfirm() == null ? 0 : shipment.receiptsAtConfirm();
            if (goodsReceipts.receiptCount(shipment.poNo()) > receiptsAtConfirm) {
                throw new ShipmentStateException("Shipment " + shipment.shipmentNo()
                        + " cannot be cancelled: goods have been received on " + shipment.poNo() + " since it was confirmed",
                        ShipmentStateException.SHIPMENT_RECEIVED);
            }
        }
        String actor = currentUserProvider.currentUser();
        requireUpdated(mapper.cancel(id, version, shipment.status(), actor), shipment);
        eventPublisher.publishEvent(new ShipmentCancelled(id, shipment.shipmentNo(), shipment.poNo(),
                shipment.supplierCode(), shipment.status() == ShipmentStatus.CONFIRMED, actor, Instant.now()));
        return Optional.of(detail(mapper.findById(id).orElseThrow()));
    }

    // ---- queries ----

    @Transactional(readOnly = true)
    Optional<ShipmentDetail> get(long id) {
        return findVisible(id).map(this::detail);
    }

    @Transactional(readOnly = true)
    ShipmentPage list(String poNo, ShipmentStatus status, int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        String supplier = currentUserProvider.currentSupplierCode().orElse(null);
        String po = poNo == null || poNo.isBlank() ? null : poNo.trim();
        long total = mapper.countAll(supplier, po, status);
        List<ShipmentSummary> content = total == 0
                ? List.of()
                : mapper.findAll(supplier, po, status, safeSize, safePage * safeSize);
        return new ShipmentPage(content, safePage, safeSize, total, (int) Math.ceil((double) total / safeSize));
    }

    @Transactional(readOnly = true)
    Optional<ShippableOrder> shippable(String poNo) {
        return purchaseOrders.findByPoNo(poNo.trim()).filter(this::visible).map(po -> {
            Map<Integer, BigDecimal> received = goodsReceipts.receivedQtyByPoLine(po.poNo());
            Map<Integer, BigDecimal> inTransit = inTransit(po.poNo(), null);
            List<ShippableLine> lines = po.lines().stream().map(l -> {
                BigDecimal rec = received.getOrDefault(l.lineNo(), BigDecimal.ZERO);
                BigDecimal transit = inTransit.getOrDefault(l.lineNo(), BigDecimal.ZERO);
                return new ShippableLine(l.lineNo(), l.itemCode(), l.orderedQty(), rec, transit,
                        l.orderedQty().subtract(rec).subtract(transit).max(BigDecimal.ZERO));
            }).toList();
            return new ShippableOrder(po.poNo(), po.supplierCode(), po.plantCode(), po.status().name(),
                    isShippable(po), lines);
        });
    }

    /** Visible shipment (supplier scope applied), for the label service. */
    @Transactional(readOnly = true)
    Optional<Shipment> findVisible(long id) {
        Optional<String> scope = currentUserProvider.currentSupplierCode();
        return mapper.findById(id).filter(s -> scope.map(code -> code.equals(s.supplierCode())).orElse(true));
    }

    // ---- packing rules ----

    /**
     * Working copy of a package: {@code parentKey} is an existing package id, or -1 - index for a package of the
     * same create request.
     */
    private record Draft(Long id, PackageType type, Long parentKey, List<ShipmentPackageLine> lines) {
    }

    private List<Draft> existingDrafts(long shipmentId) {
        Map<Long, List<ShipmentPackageLine>> linesByPackage = new HashMap<>();
        for (ShipmentPackageLine l : mapper.findLinesByShipment(shipmentId)) {
            linesByPackage.computeIfAbsent(l.packageId(), k -> new ArrayList<>()).add(l);
        }
        List<Draft> drafts = new ArrayList<>();
        for (ShipmentPackage p : mapper.findPackages(shipmentId)) {
            drafts.add(new Draft(p.id(), p.packageType(), p.parentPackageId(),
                    linesByPackage.getOrDefault(p.id(), List.of())));
        }
        return drafts;
    }

    private static List<ShipmentPackageLine> resolveLines(PurchaseOrderSnapshot po, List<LineInput> lines, int index) {
        List<String> errors = new ArrayList<>();
        List<ShipmentPackageLine> resolved = new ArrayList<>();
        Set<Integer> seen = new HashSet<>();
        for (LineInput line : lines == null ? List.<LineInput>of() : lines) {
            PurchaseOrderSnapshot.Line poLine = po.lines().stream()
                    .filter(l -> l.lineNo() == line.poLineNo()).findFirst().orElse(null);
            if (poLine == null) {
                errors.add("packages[" + index + "]: PO line " + line.poLineNo() + " does not exist on " + po.poNo());
                continue;
            }
            if (!seen.add(line.poLineNo())) {
                errors.add("packages[" + index + "]: PO line " + line.poLineNo() + " appears twice in one package");
                continue;
            }
            if (line.qty() == null || line.qty().signum() <= 0) {
                errors.add("packages[" + index + "]: quantity of PO line " + line.poLineNo() + " must be positive");
                continue;
            }
            resolved.add(new ShipmentPackageLine(null, null, poLine.lineNo(), poLine.itemCode(), line.qty()));
        }
        if (!errors.isEmpty()) {
            throw new ShipmentValidationException(errors);
        }
        return resolved;
    }

    /**
     * SINGLE = one item, MIXED = at least two items, MASTER = no lines and only SINGLE/MIXED children; a parent must
     * be a MASTER of the same shipment. {@code complete} (on confirm) also requires at least one package with lines
     * and every MASTER to hold at least one package.
     */
    private static void validateStructure(List<Draft> drafts, boolean complete) {
        List<String> errors = new ArrayList<>();
        if (drafts.size() > MAX_PACKAGES) {
            errors.add("A shipment can have at most " + MAX_PACKAGES + " packages");
        }
        Map<Long, Draft> byKey = new HashMap<>();
        for (int i = 0; i < drafts.size(); i++) {
            Draft d = drafts.get(i);
            byKey.put(d.id != null ? d.id : -1L - i, d);
        }
        Map<Long, Integer> children = new HashMap<>();
        Set<Integer> poLines = new HashSet<>();
        for (int i = 0; i < drafts.size(); i++) {
            Draft d = drafts.get(i);
            String name = d.id != null ? "package " + d.id : "packages[" + i + "]";
            if (d.type == null) {
                errors.add(name + ": type is required");
                continue;
            }
            long distinctItems = d.lines.stream().map(ShipmentPackageLine::itemCode).distinct().count();
            d.lines.forEach(l -> poLines.add(l.poLineNo()));
            switch (d.type) {
                case SINGLE -> {
                    if (distinctItems != 1) {
                        errors.add(name + ": a SINGLE package must contain exactly one item");
                    }
                }
                case MIXED -> {
                    if (distinctItems < 2) {
                        errors.add(name + ": a MIXED package must contain at least two different items");
                    }
                }
                case MASTER -> {
                    if (!d.lines.isEmpty()) {
                        errors.add(name + ": a MASTER package contains only packages, no item lines");
                    }
                    if (d.parentKey != null) {
                        errors.add(name + ": a MASTER package cannot be placed inside another package");
                    }
                }
            }
            if (d.parentKey != null && d.type != PackageType.MASTER) {
                Draft parent = byKey.get(d.parentKey);
                if (parent == null || parent.type != PackageType.MASTER) {
                    errors.add(name + ": the parent package must be a MASTER package of the same shipment");
                } else {
                    children.merge(d.parentKey, 1, Integer::sum);
                }
            }
        }
        if (poLines.size() > MAX_PO_LINES) {
            errors.add("A shipment can cover at most " + MAX_PO_LINES + " PO lines");
        }
        if (complete) {
            if (drafts.stream().allMatch(d -> d.lines.isEmpty())) {
                errors.add("The shipment has no packed items");
            }
            for (int i = 0; i < drafts.size(); i++) {
                Draft d = drafts.get(i);
                long key = d.id != null ? d.id : -1L - i;
                if (d.type == PackageType.MASTER && !children.containsKey(key)) {
                    errors.add("package " + d.id + ": a MASTER package must contain at least one package");
                }
            }
        }
        if (!errors.isEmpty()) {
            throw new ShipmentValidationException(errors);
        }
    }

    /** Must be called while holding the PO row lock. */
    private void checkQuantities(PurchaseOrderSnapshot po, List<Draft> drafts, String ownShipmentNo) {
        Map<Integer, BigDecimal> requested = new TreeMap<>();
        for (Draft d : drafts) {
            d.lines.forEach(l -> requested.merge(l.poLineNo(), l.qty(), BigDecimal::add));
        }
        Map<Integer, BigDecimal> received = goodsReceipts.receivedQtyByPoLine(po.poNo());
        Map<Integer, BigDecimal> inTransit = inTransit(po.poNo(), ownShipmentNo);
        List<OverShipmentException.LineViolation> violations = new ArrayList<>();
        for (Map.Entry<Integer, BigDecimal> e : requested.entrySet()) {
            PurchaseOrderSnapshot.Line poLine = po.lines().stream()
                    .filter(l -> l.lineNo() == e.getKey()).findFirst().orElseThrow();
            BigDecimal rec = received.getOrDefault(e.getKey(), BigDecimal.ZERO);
            BigDecimal transit = inTransit.getOrDefault(e.getKey(), BigDecimal.ZERO);
            BigDecimal remaining = poLine.orderedQty().subtract(rec).subtract(transit);
            if (e.getValue().compareTo(remaining) > 0) {
                violations.add(new OverShipmentException.LineViolation(e.getKey(), poLine.itemCode(),
                        poLine.orderedQty(), rec, transit, remaining.max(BigDecimal.ZERO), e.getValue()));
            }
        }
        if (!violations.isEmpty()) {
            throw new OverShipmentException(po.poNo(), violations);
        }
    }

    /** Quantity per PO line on CONFIRMED shipments that have not been received yet (optionally excluding one). */
    private Map<Integer, BigDecimal> inTransit(String poNo, String excludeShipmentNo) {
        Set<String> arrived = new HashSet<>(goodsReceipts.receivedShipmentNos(poNo));
        Map<Integer, BigDecimal> result = new HashMap<>();
        for (ShippedQuantity q : mapper.findConfirmedQtyByPoNo(poNo)) {
            if (!arrived.contains(q.shipmentNo()) && !q.shipmentNo().equals(excludeShipmentNo)) {
                result.merge(q.poLineNo(), q.qty(), BigDecimal::add);
            }
        }
        return result;
    }

    // ---- helpers ----

    private long insertPackage(long shipmentId, Draft draft, Long parentId) {
        long packageId = mapper.nextPackageId();
        mapper.insertPackage(packageId, shipmentId, String.format("PKG-%08d", packageId), draft.type, parentId);
        for (ShipmentPackageLine l : draft.lines) {
            mapper.insertLine(packageId, l.poLineNo(), l.itemCode(), l.qty());
        }
        return packageId;
    }

    private ShipmentDetail detail(Shipment s) {
        List<ShipmentPackage> packages = mapper.findPackages(s.id());
        Map<Long, List<ShipmentPackageLine>> linesByPackage = new LinkedHashMap<>();
        Map<Integer, BigDecimal> totals = new TreeMap<>();
        Map<Integer, String> items = new HashMap<>();
        for (ShipmentPackageLine l : mapper.findLinesByShipment(s.id())) {
            linesByPackage.computeIfAbsent(l.packageId(), k -> new ArrayList<>()).add(l);
            totals.merge(l.poLineNo(), l.qty(), BigDecimal::add);
            items.put(l.poLineNo(), l.itemCode());
        }
        Map<Long, Integer> childCounts = new HashMap<>();
        packages.stream().filter(p -> p.parentPackageId() != null)
                .forEach(p -> childCounts.merge(p.parentPackageId(), 1, Integer::sum));
        List<ShipmentDetail.PackageView> views = packages.stream()
                .map(p -> new ShipmentDetail.PackageView(p.id(), p.packageNo(), p.packageType(), p.parentPackageId(),
                        p.labelPrintCount(), childCounts.getOrDefault(p.id(), 0),
                        linesByPackage.getOrDefault(p.id(), List.of())))
                .toList();
        List<ShipmentDetail.LineTotal> lineTotals = totals.entrySet().stream()
                .map(e -> new ShipmentDetail.LineTotal(e.getKey(), items.get(e.getKey()), e.getValue()))
                .toList();
        return new ShipmentDetail(s.id(), s.shipmentNo(), s.supplierCode(), s.poNo(), s.shipToPlantCode(),
                s.shipDate(), s.carrier(), s.trackingNo(), s.eta(), s.status(), s.confirmedBy(), s.confirmedAt(),
                s.cancelledBy(), s.cancelledAt(), s.createdBy(), s.createdAt(), s.updatedBy(), s.updatedAt(),
                s.version(), views, lineTotals);
    }

    private boolean visible(PurchaseOrderSnapshot po) {
        return currentUserProvider.currentSupplierCode().map(code -> code.equals(po.supplierCode())).orElse(true);
    }

    private static boolean isShippable(PurchaseOrderSnapshot po) {
        return po.status() == PurchaseOrderStatus.APPROVED || po.status() == PurchaseOrderStatus.PARTIALLY_RECEIVED;
    }

    private static void requireShippable(PurchaseOrderSnapshot po) {
        if (!isShippable(po)) {
            throw new ShipmentStateException("Purchase order " + po.poNo() + " is " + po.status()
                    + "; only APPROVED or PARTIALLY_RECEIVED orders can be shipped", ShipmentStateException.PO_NOT_SHIPPABLE);
        }
    }

    private static void requireDraft(Shipment s) {
        if (s.status() != ShipmentStatus.DRAFT) {
            throw new ShipmentStateException("Shipment " + s.shipmentNo() + " is " + s.status()
                    + "; only DRAFT shipments can be changed or confirmed", ShipmentStateException.SHIPMENT_STATE);
        }
    }

    private static void requireUpdated(int updated, Shipment s) {
        if (updated == 0) {
            throw new ShipmentStateException("Shipment " + s.shipmentNo()
                    + " was modified concurrently (stale version) or changed status", ShipmentStateException.SHIPMENT_CONFLICT);
        }
    }

    private static void validateHeader(HeaderInput header) {
        if (header.eta() != null && header.shipDate() != null && header.eta().isBefore(header.shipDate())) {
            throw new ShipmentValidationException(List.of("eta must not be before shipDate"));
        }
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
