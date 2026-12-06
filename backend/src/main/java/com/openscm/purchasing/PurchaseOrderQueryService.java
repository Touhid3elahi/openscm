package com.openscm.purchasing;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
class PurchaseOrderQueryService implements PurchaseOrderQuery {

    private final PurchaseOrderMapper mapper;

    PurchaseOrderQueryService(PurchaseOrderMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public Optional<PurchaseOrderSnapshot> findByPoNo(String poNo) {
        return mapper.findByPoNo(poNo).map(this::toSnapshot);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<PurchaseOrderSnapshot> lockForReceipt(String poNo) {
        return mapper.findByPoNoForUpdate(poNo).map(this::toSnapshot);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<PurchaseOrderSnapshot> lockForInvoice(String poNo) {
        return mapper.findByPoNoForUpdate(poNo).map(this::toSnapshot);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<PurchaseOrderSnapshot> lockForShipment(String poNo) {
        return mapper.findByPoNoForUpdate(poNo).map(this::toSnapshot);
    }

    @Override
    public List<PurchaseOrderReportRow> findForReport(LocalDate from, LocalDate to) {
        return mapper.findForReport(from, to);
    }

    @Override
    public List<PurchaseOrderStatusCount> countByStatus() {
        return mapper.countByStatus();
    }

    private PurchaseOrderSnapshot toSnapshot(PurchaseOrder header) {
        List<PurchaseOrderSnapshot.Line> lines = mapper.findLinesByPoId(header.id()).stream()
                .map(l -> new PurchaseOrderSnapshot.Line(l.lineNo(), l.itemCode(), l.quantity(), l.unitPrice()))
                .toList();
        return new PurchaseOrderSnapshot(
                header.poNo(),
                header.status(),
                header.supplierCode(),
                header.plantCode(),
                header.currency(),
                lines,
                header.orderDate(),
                header.requestedDeliveryDate(),
                header.remarks());
    }
}
