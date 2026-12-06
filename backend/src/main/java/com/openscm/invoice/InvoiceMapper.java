package com.openscm.invoice;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** SQL lives in resources/mapper/invoice/InvoiceMapper.xml */
@Mapper
interface InvoiceMapper {

    long nextInvoiceId();

    void insertInvoice(
            @Param("id") long id,
            @Param("invoiceNo") String invoiceNo,
            @Param("supplierCode") String supplierCode,
            @Param("poNo") String poNo,
            @Param("invoiceDate") LocalDate invoiceDate,
            @Param("currency") String currency,
            @Param("totalAmount") BigDecimal totalAmount,
            @Param("createdBy") String createdBy,
            @Param("source") InvoiceSource source,
            @Param("ediMessageId") Long ediMessageId);

    void insertLine(
            @Param("invoiceId") long invoiceId,
            @Param("poLineNo") int poLineNo,
            @Param("itemCode") String itemCode,
            @Param("quantity") BigDecimal quantity,
            @Param("unitPrice") BigDecimal unitPrice,
            @Param("amount") BigDecimal amount);

    Optional<Invoice> findById(@Param("id") long id);

    List<InvoiceLine> findLinesByInvoiceId(@Param("invoiceId") long invoiceId);

    List<Invoice> findAll(
            @Param("poNo") String poNo,
            @Param("status") InvoiceStatus status,
            @Param("limit") int limit,
            @Param("offset") int offset);

    long countAll(@Param("poNo") String poNo, @Param("status") InvoiceStatus status);

    long countByEdiMessageId(@Param("ediMessageId") long ediMessageId);

    long countByInvoiceNo(@Param("supplierCode") String supplierCode, @Param("invoiceNo") String invoiceNo);

    /** Quantity per PO line over the invoices of the order created up to and including {@code upToInvoiceId}. */
    List<InvoicedQuantity> sumInvoicedByPoNo(@Param("poNo") String poNo, @Param("upToInvoiceId") Long upToInvoiceId);

    int applyMatch(
            @Param("id") long id,
            @Param("version") int version,
            @Param("status") InvoiceStatus status,
            @Param("matchResult") String matchResult);

    int approvePayment(@Param("id") long id, @Param("version") int version, @Param("actor") String actor);

    int releaseHold(
            @Param("id") long id,
            @Param("version") int version,
            @Param("actor") String actor,
            @Param("comment") String comment);

    int reject(
            @Param("id") long id,
            @Param("version") int version,
            @Param("actor") String actor,
            @Param("comment") String comment);

    List<InvoiceSummary> findSummariesByPoNos(@Param("poNos") List<String> poNos);

    List<InvoiceStatusCount> countByStatus();
}
