package com.openscm.purchasing;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** SQL lives in resources/mapper/purchasing/PurchaseOrderMapper.xml */
@Mapper
interface PurchaseOrderMapper {

    long nextPoNoSeq();

    long nextOrderId();

    void insertOrder(
            @Param("id") long id,
            @Param("poNo") String poNo,
            @Param("supplierCode") String supplierCode,
            @Param("plantCode") String plantCode,
            @Param("orderDate") LocalDate orderDate,
            @Param("requestedDeliveryDate") LocalDate requestedDeliveryDate,
            @Param("remarks") String remarks,
            @Param("status") PurchaseOrderStatus status,
            @Param("currency") String currency,
            @Param("totalAmount") BigDecimal totalAmount,
            @Param("createdBy") String createdBy,
            @Param("updatedBy") String updatedBy);

    void insertLine(
            @Param("poId") long poId,
            @Param("lineNo") int lineNo,
            @Param("itemCode") String itemCode,
            @Param("quantity") BigDecimal quantity,
            @Param("unitPrice") BigDecimal unitPrice,
            @Param("amount") BigDecimal amount,
            @Param("deliveryDate") LocalDate deliveryDate);

    Optional<PurchaseOrder> findByPoNo(@Param("poNo") String poNo);

    Optional<PurchaseOrder> findByPoNoForUpdate(@Param("poNo") String poNo);

    List<PurchaseOrderLine> findLinesByPoId(@Param("poId") long poId);

    List<PurchaseOrder> findAll(
            @Param("supplierCode") String supplierCode,
            @Param("status") PurchaseOrderStatus status,
            @Param("orderDateFrom") LocalDate orderDateFrom,
            @Param("orderDateTo") LocalDate orderDateTo,
            @Param("limit") int limit,
            @Param("offset") int offset);

    long countAll(
            @Param("supplierCode") String supplierCode,
            @Param("status") PurchaseOrderStatus status,
            @Param("orderDateFrom") LocalDate orderDateFrom,
            @Param("orderDateTo") LocalDate orderDateTo);

    int updateOrder(
            @Param("id") long id,
            @Param("version") int version,
            @Param("supplierCode") String supplierCode,
            @Param("plantCode") String plantCode,
            @Param("orderDate") LocalDate orderDate,
            @Param("requestedDeliveryDate") LocalDate requestedDeliveryDate,
            @Param("remarks") String remarks,
            @Param("currency") String currency,
            @Param("totalAmount") BigDecimal totalAmount,
            @Param("updatedBy") String updatedBy);

    void deleteLinesByPoId(@Param("poId") long poId);

    /** DRAFT -> SUBMITTED, stamps submitted_at (guarded by version and status). */
    int submit(
            @Param("id") long id,
            @Param("version") int version,
            @Param("updatedBy") String updatedBy);

    int approve(
            @Param("id") long id,
            @Param("version") int version,
            @Param("updatedBy") String updatedBy);

    int reject(
            @Param("id") long id,
            @Param("version") int version,
            @Param("rejectionReason") String rejectionReason,
            @Param("updatedBy") String updatedBy);

    int applyReceiptStatus(
            @Param("id") long id,
            @Param("status") PurchaseOrderStatus status,
            @Param("updatedBy") String updatedBy);

    int reopen(
            @Param("id") long id,
            @Param("version") int version,
            @Param("updatedBy") String updatedBy);

    List<PurchaseOrderReportRow> findForReport(@Param("from") LocalDate from, @Param("to") LocalDate to);

    List<PurchaseOrderStatusCount> countByStatus();
}
