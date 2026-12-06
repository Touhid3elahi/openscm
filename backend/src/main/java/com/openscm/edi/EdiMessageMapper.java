package com.openscm.edi;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** SQL lives in resources/mapper/edi/EdiMessageMapper.xml */
@Mapper
interface EdiMessageMapper {

    long nextMessageId();

    long nextControlNumber();

    void insert(
            @Param("id") long id,
            @Param("direction") EdiDirection direction,
            @Param("transactionSet") String transactionSet,
            @Param("poNo") String poNo,
            @Param("controlNumber") String controlNumber,
            @Param("status") EdiStatus status,
            @Param("payload") String payload,
            @Param("shipmentId") String shipmentId,
            @Param("errorText") String errorText);

    /**
     * Inbound 810 row. {@code acceptedInvoiceKey} (supplier|invoice no) is set only for accepted (RECEIVED) rows;
     * its unique constraint rejects a concurrent second acceptance with a DuplicateKeyException.
     */
    void insertInvoice(
            @Param("id") long id,
            @Param("poNo") String poNo,
            @Param("controlNumber") String controlNumber,
            @Param("status") EdiStatus status,
            @Param("payload") String payload,
            @Param("invoiceNo") String invoiceNo,
            @Param("supplierCode") String supplierCode,
            @Param("acceptedInvoiceKey") String acceptedInvoiceKey,
            @Param("errorText") String errorText);

    /** Inbound 810 accepted (RECEIVED/PROCESSED) for the same supplier invoice key. */
    long countAcceptedInvoice(@Param("acceptedInvoiceKey") String acceptedInvoiceKey);

    /** RECEIVED -> PROCESSED and link the created invoice; returns 0 when the message is in any other state. */
    int markInvoiceProcessed(@Param("id") long id, @Param("invoiceId") long invoiceId);

    /** RECEIVED -> PROCESSED; returns 0 when the message is in any other state. */
    int markProcessed(@Param("id") long id);

    /**
     * RECEIVED -> FAILED with a reason (also releases an 810's accepted invoice key so a corrected file can be
     * sent); returns 0 when the message is in any other state.
     */
    int markFailed(@Param("id") long id, @Param("errorText") String errorText);

    /** Outbound 997 row acknowledging {@code relatedMessageId}; unique per inbound message (DuplicateKeyException). */
    void insertAcknowledgment(
            @Param("id") long id,
            @Param("poNo") String poNo,
            @Param("controlNumber") String controlNumber,
            @Param("payload") String payload,
            @Param("relatedMessageId") long relatedMessageId);

    /** Number of 997s stored for the inbound message (0 or 1). */
    long countAcknowledgments(@Param("relatedMessageId") long relatedMessageId);

    /** The 997 acknowledging the inbound message, with payload. */
    Optional<EdiMessage> findAcknowledgment(@Param("relatedMessageId") long relatedMessageId);

    /** Inbound 856 for the same PO and shipment that was accepted (RECEIVED/PROCESSED). */
    long countAcceptedAsn(@Param("poNo") String poNo, @Param("shipmentId") String shipmentId);

    Optional<EdiMessage> findById(@Param("id") long id);

    List<EdiMessage> findAll(
            @Param("poNo") String poNo,
            @Param("transactionSet") String transactionSet,
            @Param("limit") int limit,
            @Param("offset") int offset);

    long countAll(@Param("poNo") String poNo, @Param("transactionSet") String transactionSet);

    List<EdiMessageCount> countByTypeAndStatusSince(@Param("since") LocalDateTime since);
}
