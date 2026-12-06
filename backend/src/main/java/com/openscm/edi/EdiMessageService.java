package com.openscm.edi;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import com.openscm.masterdata.MasterdataService;
import com.openscm.purchasing.PurchaseOrderQuery;
import com.openscm.purchasing.PurchaseOrderSnapshot;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Generates outbound 850 interchanges for approved purchase orders and serves stored EDI messages. */
@Service
@Transactional(readOnly = true)
class EdiMessageService {

    static final String TRANSACTION_SET_850 = "850";
    static final String TRANSACTION_SET_856 = "856";
    static final String TRANSACTION_SET_810 = "810";
    private static final String DEFAULT_UNIT = "EA";
    private static final int MAX_PAGE_SIZE = 100;

    private final PurchaseOrderQuery purchaseOrderQuery;
    private final MasterdataService masterdata;
    private final EdiMessageMapper mapper;
    private final X12PurchaseOrderWriter writer = new X12PurchaseOrderWriter();
    private final String senderId;
    private final String receiverId;
    private final String buyerName;

    EdiMessageService(
            PurchaseOrderQuery purchaseOrderQuery,
            MasterdataService masterdata,
            EdiMessageMapper mapper,
            @Value("${openscm.edi.sender-id:OPENSCM}") String senderId,
            @Value("${openscm.edi.receiver-id:SUPPLIER}") String receiverId,
            @Value("${openscm.edi.buyer-name:OpenSCM Buyer}") String buyerName) {
        this.purchaseOrderQuery = purchaseOrderQuery;
        this.masterdata = masterdata;
        this.mapper = mapper;
        this.senderId = senderId;
        this.receiverId = receiverId;
        this.buyerName = buyerName;
    }

    /** Builds the 850 for the order and stores it as GENERATED. Exactly one message per call. */
    @Transactional
    void generate850(String poNo) {
        PurchaseOrderSnapshot po = purchaseOrderQuery.findByPoNo(poNo)
                .orElseThrow(() -> new IllegalStateException("Purchase order not found for EDI 850: " + poNo));

        long control = mapper.nextControlNumber();
        X12PurchaseOrderWriter.Interchange interchange = new X12PurchaseOrderWriter.Interchange(
                senderId, receiverId, control, LocalDateTime.now());
        String payload = writer.write(interchange, toOrder(po));

        mapper.insert(
                mapper.nextMessageId(),
                EdiDirection.OUT,
                TRANSACTION_SET_850,
                poNo,
                X12PurchaseOrderWriter.controlNumber(control),
                EdiStatus.GENERATED,
                payload,
                null,
                null);
    }

    EdiMessagePage list(String poNo, String transactionSet, int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        List<EdiMessage> content = mapper.findAll(poNo, transactionSet, safeSize, safePage * safeSize);
        long total = mapper.countAll(poNo, transactionSet);
        int totalPages = (int) ((total + safeSize - 1) / safeSize);
        return new EdiMessagePage(content, safePage, safeSize, total, totalPages);
    }

    Optional<EdiMessage> find(long id) {
        return mapper.findById(id);
    }

    /**
     * One message with its errors and, for an inbound 856 or 810, the parsed view of the stored file and its 997.
     */
    Optional<EdiMessageDetail> detail(long id) {
        return mapper.findById(id).map(m -> {
            EdiMessageDetail.ParsedAsn parsed = null;
            if (m.direction() == EdiDirection.IN && TRANSACTION_SET_856.equals(m.transactionSet())) {
                X12AsnReader.Asn asn = new X12AsnReader().read(m.payload()).asn();
                parsed = new EdiMessageDetail.ParsedAsn(
                        asn.shipmentId(),
                        asn.shipDate(),
                        asn.poNo(),
                        asn.lines().stream()
                                .map(l -> new EdiMessageDetail.ParsedLine(
                                        l.position(), l.poLineNo(), l.itemCode(), l.shippedQty()))
                                .toList());
            }
            EdiMessageDetail.ParsedInvoice parsedInvoice = null;
            if (m.direction() == EdiDirection.IN && TRANSACTION_SET_810.equals(m.transactionSet())) {
                X12InvoiceReader.Invoice inv = new X12InvoiceReader().read(m.payload()).invoice();
                parsedInvoice = new EdiMessageDetail.ParsedInvoice(
                        inv.invoiceNo(),
                        inv.invoiceDate(),
                        inv.poNo(),
                        inv.supplierCode(),
                        inv.currency(),
                        inv.totalAmount(),
                        inv.lines().stream()
                                .map(l -> new EdiMessageDetail.ParsedInvoiceLine(l.position(), l.poLineNo(),
                                        l.quantity(), l.unitOfMeasure(), l.unitPrice(), l.buyerPart()))
                                .toList());
            }
            List<String> errors = m.errorText() == null || m.errorText().isBlank()
                    ? List.of()
                    : List.of(m.errorText().split("\\R"));
            EdiMessageDetail.Acknowledgment acknowledgment = m.direction() == EdiDirection.IN
                    ? mapper.findAcknowledgment(m.id()).map(EdiMessageService::toAcknowledgment).orElse(null)
                    : null;
            return new EdiMessageDetail(m, errors, parsed, parsedInvoice, acknowledgment);
        });
    }

    private static EdiMessageDetail.Acknowledgment toAcknowledgment(EdiMessage ack) {
        X12AcknowledgmentWriter.Code code = X12AcknowledgmentWriter.codeOf(ack.payload());
        return new EdiMessageDetail.Acknowledgment(ack.id(), ack.controlNumber(), code == null ? null : code.name(),
                ack.createdAt());
    }

    private X12PurchaseOrderWriter.Order toOrder(PurchaseOrderSnapshot po) {
        String supplierName = masterdata.findActiveSupplier(po.supplierCode())
                .map(s -> s.name()).orElse(po.supplierCode());
        String plantName = masterdata.findActivePlant(po.plantCode())
                .map(p -> p.name()).orElse(po.plantCode());
        List<X12PurchaseOrderWriter.Line> lines = po.lines().stream()
                .map(l -> new X12PurchaseOrderWriter.Line(
                        l.lineNo(), l.itemCode(), l.orderedQty(), unitOfMeasure(l.itemCode()), l.unitPrice()))
                .toList();
        return new X12PurchaseOrderWriter.Order(
                po.poNo(),
                po.orderDate(),
                po.requestedDeliveryDate(),
                po.remarks(),
                new X12PurchaseOrderWriter.Party(buyerName, senderId),
                new X12PurchaseOrderWriter.Party(supplierName, po.supplierCode()),
                new X12PurchaseOrderWriter.Party(plantName, po.plantCode()),
                lines);
    }

    private String unitOfMeasure(String itemCode) {
        return masterdata.findActiveItem(itemCode).map(i -> i.unitOfMeasure()).orElse(DEFAULT_UNIT);
    }
}
