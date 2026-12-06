package com.openscm.edi;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import com.openscm.events.AsnProcessingFailed;
import com.openscm.events.AsnReceived;
import com.openscm.events.EdiInvoiceFailed;
import com.openscm.events.InvoiceReceivedViaEdi;
import com.openscm.identity.CurrentUserProvider;
import com.openscm.invoice.InvoiceQuery;
import com.openscm.purchasing.PurchaseOrderQuery;
import com.openscm.purchasing.PurchaseOrderSnapshot;
import com.openscm.purchasing.PurchaseOrderStatus;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Accepts inbound X12 856 and 810 files: parses and validates them, stores the interchange as an IN message
 * (RECEIVED, or FAILED with the reason) and publishes {@link AsnReceived} / {@link InvoiceReceivedViaEdi}.
 * Rejections are returned as a result (not thrown) so the FAILED row and its audit event are committed.
 */
@Service
@Transactional
class EdiInboundService {

    private static final int ID_COLUMN_LENGTH = 30;
    /** Event payloads must stay small (event_publication.serialized_event is 4000 chars). */
    private static final int REASON_MAX_LENGTH = 500;

    enum Outcome {
        ACCEPTED,
        /** Malformed file or unknown purchase order: 422. */
        REJECTED,
        /** Purchase order in the wrong state, duplicate shipment or duplicate supplier invoice number: 409. */
        CONFLICT
    }

    record Result(long messageId, Outcome outcome, String transactionSet, String poNo, String shipmentId,
                  String invoiceNo, int lineCount, List<String> errors) {
    }

    private final EdiMessageMapper mapper;
    private final PurchaseOrderQuery purchaseOrders;
    private final InvoiceQuery invoices;
    private final CurrentUserProvider currentUserProvider;
    private final ApplicationEventPublisher eventPublisher;
    private final X12AsnReader reader = new X12AsnReader();
    private final X12InvoiceReader invoiceReader = new X12InvoiceReader();

    EdiInboundService(
            EdiMessageMapper mapper,
            PurchaseOrderQuery purchaseOrders,
            InvoiceQuery invoices,
            CurrentUserProvider currentUserProvider,
            ApplicationEventPublisher eventPublisher) {
        this.mapper = mapper;
        this.purchaseOrders = purchaseOrders;
        this.invoices = invoices;
        this.currentUserProvider = currentUserProvider;
        this.eventPublisher = eventPublisher;
    }

    Result receive856(String payload) {
        X12AsnReader.Result parsed = reader.read(payload);
        X12AsnReader.Asn asn = parsed.asn();
        if (!parsed.ok()) {
            return fail(payload, asn, Outcome.REJECTED, parsed.errors());
        }

        // Row lock on the PO serializes this check against concurrent identical uploads and receipts.
        PurchaseOrderSnapshot po = purchaseOrders.lockForReceipt(asn.poNo()).orElse(null);
        if (po == null) {
            return fail(payload, asn, Outcome.REJECTED, List.of("Unknown purchase order: " + asn.poNo()));
        }
        if (po.status() != PurchaseOrderStatus.APPROVED && po.status() != PurchaseOrderStatus.PARTIALLY_RECEIVED) {
            return fail(payload, asn, Outcome.CONFLICT, List.of("Purchase order " + asn.poNo() + " is "
                    + po.status() + "; an ASN can only be accepted for APPROVED or PARTIALLY_RECEIVED orders"));
        }
        if (mapper.countAcceptedAsn(asn.poNo(), asn.shipmentId()) > 0) {
            return fail(payload, asn, Outcome.CONFLICT, List.of("Duplicate ASN: shipment " + asn.shipmentId()
                    + " was already received for purchase order " + asn.poNo()));
        }

        long id = store(payload, asn, EdiStatus.RECEIVED, null);
        String actor = currentUserProvider.currentUser();
        eventPublisher.publishEvent(new AsnReceived(
                id,
                asn.poNo(),
                asn.shipmentId(),
                asn.shipDate(),
                actor,
                Instant.now(),
                asn.lines().stream()
                        .map(l -> new AsnReceived.Line(l.poLineNo(), l.itemCode(), l.shippedQty()))
                        .toList()));
        return new Result(id, Outcome.ACCEPTED, X12AsnReader.TRANSACTION_SET, asn.poNo(), asn.shipmentId(), null,
                asn.lines().size(), List.of());
    }

    private Result fail(String payload, X12AsnReader.Asn asn, Outcome outcome, List<String> errors) {
        long id = store(payload, asn, EdiStatus.FAILED, String.join("\n", errors));
        eventPublisher.publishEvent(new AsnProcessingFailed(
                id,
                truncate(asn.poNo()),
                truncate(asn.shipmentId()),
                truncate(String.join("; ", errors), REASON_MAX_LENGTH),
                currentUserProvider.currentUser(),
                Instant.now()));
        return new Result(id, outcome, X12AsnReader.TRANSACTION_SET, asn.poNo(), asn.shipmentId(), null,
                asn.lines().size(), errors);
    }

    private long store(String payload, X12AsnReader.Asn asn, EdiStatus status, String errorText) {
        long id = mapper.nextMessageId();
        mapper.insert(
                id,
                EdiDirection.IN,
                X12AsnReader.TRANSACTION_SET,
                truncate(asn.poNo()),
                asn.interchangeControl(),
                status,
                payload,
                truncate(asn.shipmentId()),
                errorText);
        return id;
    }

    /**
     * Inbound 810: the file must be valid, the PO known and PARTIALLY_RECEIVED/RECEIVED, every IT101 a line of the
     * PO, and the supplier invoice number new. Duplicates are race-safe: the PO row lock serializes uploads for the
     * same order, and the unique accepted_invoice_key catches the same supplier invoice sent for different orders.
     */
    Result receive810(String payload) {
        X12InvoiceReader.Result parsed = invoiceReader.read(payload);
        X12InvoiceReader.Invoice invoice = parsed.invoice();
        if (!parsed.ok()) {
            return fail810(payload, invoice, Outcome.REJECTED, parsed.errors());
        }

        PurchaseOrderSnapshot po = purchaseOrders.lockForInvoice(invoice.poNo()).orElse(null);
        if (po == null) {
            return fail810(payload, invoice, Outcome.REJECTED, List.of("Unknown purchase order: " + invoice.poNo()));
        }
        List<String> errors = new ArrayList<>();
        String currency = invoice.currency() != null ? invoice.currency() : po.currency();
        if (invoice.currency() == null) {
            errors.addAll(X12InvoiceReader.checkTotal(invoice, currency));
        }
        Set<Integer> poLines = po.lines().stream().map(PurchaseOrderSnapshot.Line::lineNo).collect(Collectors.toSet());
        for (X12InvoiceReader.Line line : invoice.lines()) {
            if (!poLines.contains(line.poLineNo())) {
                errors.add("IT1 line " + line.position() + ": purchase order " + invoice.poNo() + " has no line "
                        + line.poLineNo());
            }
        }
        if (!errors.isEmpty()) {
            return fail810(payload, invoice, Outcome.REJECTED, errors);
        }
        if (po.status() != PurchaseOrderStatus.PARTIALLY_RECEIVED && po.status() != PurchaseOrderStatus.RECEIVED) {
            return fail810(payload, invoice, Outcome.CONFLICT, List.of("Purchase order " + invoice.poNo() + " is "
                    + po.status() + "; an invoice can only be accepted for PARTIALLY_RECEIVED or RECEIVED orders"));
        }
        String key = invoiceKey(invoice);
        if (invoices.existsInvoiceNo(invoice.supplierCode(), invoice.invoiceNo())
                || mapper.countAcceptedInvoice(key) > 0) {
            return fail810(payload, invoice, Outcome.CONFLICT, List.of(duplicateInvoice(invoice)));
        }

        long id = mapper.nextMessageId();
        try {
            mapper.insertInvoice(id, invoice.poNo(), invoice.interchangeControl(), EdiStatus.RECEIVED, payload,
                    invoice.invoiceNo(), invoice.supplierCode(), key, null);
        } catch (DuplicateKeyException ex) {
            // A concurrent upload of the same supplier invoice (for another PO) committed first.
            return fail810(payload, invoice, Outcome.CONFLICT, List.of(duplicateInvoice(invoice)));
        }
        eventPublisher.publishEvent(new InvoiceReceivedViaEdi(
                id,
                invoice.invoiceNo(),
                invoice.supplierCode(),
                invoice.poNo(),
                invoice.invoiceDate(),
                currency,
                invoice.totalAmount(),
                currentUserProvider.currentUser(),
                Instant.now(),
                invoice.lines().stream()
                        .map(l -> new InvoiceReceivedViaEdi.Line(l.poLineNo(), l.quantity(), l.unitPrice()))
                        .toList()));
        return new Result(id, Outcome.ACCEPTED, X12InvoiceReader.TRANSACTION_SET, invoice.poNo(), null,
                invoice.invoiceNo(), invoice.lines().size(), List.of());
    }

    private Result fail810(String payload, X12InvoiceReader.Invoice invoice, Outcome outcome, List<String> errors) {
        long id = mapper.nextMessageId();
        mapper.insertInvoice(id, truncate(invoice.poNo()), invoice.interchangeControl(), EdiStatus.FAILED, payload,
                truncate(invoice.invoiceNo(), 40), truncate(invoice.supplierCode(), 20), null,
                String.join("\n", errors));
        eventPublisher.publishEvent(new EdiInvoiceFailed(
                id,
                truncate(invoice.invoiceNo(), 40),
                truncate(invoice.supplierCode(), 20),
                truncate(invoice.poNo()),
                truncate(String.join("; ", errors), REASON_MAX_LENGTH),
                currentUserProvider.currentUser(),
                Instant.now()));
        return new Result(id, outcome, X12InvoiceReader.TRANSACTION_SET, invoice.poNo(), null, invoice.invoiceNo(),
                invoice.lines().size(), errors);
    }

    private static String invoiceKey(X12InvoiceReader.Invoice invoice) {
        return invoice.supplierCode() + "|" + invoice.invoiceNo();
    }

    private static String duplicateInvoice(X12InvoiceReader.Invoice invoice) {
        return "Duplicate invoice: invoice " + invoice.invoiceNo() + " was already received for supplier "
                + invoice.supplierCode();
    }

    private static String truncate(String value) {
        return truncate(value, ID_COLUMN_LENGTH);
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() > max ? value.substring(0, max) : value;
    }
}
