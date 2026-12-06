package com.openscm.receiving;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** SQL lives in resources/mapper/receiving/ExpectedReceiptMapper.xml */
@Mapper
interface ExpectedReceiptMapper {

    long nextId();

    void insert(
            @Param("id") long id,
            @Param("poNo") String poNo,
            @Param("shipmentId") String shipmentId,
            @Param("shipDate") LocalDate shipDate,
            @Param("ediMessageId") long ediMessageId);

    void insertLine(
            @Param("expectedReceiptId") long expectedReceiptId,
            @Param("asnLineNo") int asnLineNo,
            @Param("poLineNo") Integer poLineNo,
            @Param("itemCode") String itemCode,
            @Param("shippedQty") BigDecimal shippedQty,
            @Param("status") String status,
            @Param("exceptionCode") String exceptionCode,
            @Param("exceptionDetail") String exceptionDetail);

    Optional<ExpectedReceipt> findById(@Param("id") long id);

    /** Expected receipts already created for this EDI message or for the same PO + shipment (replay / duplicate). */
    long countExisting(
            @Param("ediMessageId") long ediMessageId,
            @Param("poNo") String poNo,
            @Param("shipmentId") String shipmentId);

    List<ExpectedReceipt> findAll(
            @Param("poNo") String poNo,
            @Param("status") String status,
            @Param("limit") int limit);

    List<ExpectedReceiptLine> findLines(@Param("expectedReceiptId") long expectedReceiptId);

    /** Open (EXPECTED) quantity already promised by other ASNs, per PO line (OK lines only). */
    List<ReceivedQuantity> sumOpenExpectedByPoNo(@Param("poNo") String poNo);

    /** EXPECTED -> CONFIRMED guarded in SQL; 0 when it was already confirmed. */
    int confirm(
            @Param("id") long id,
            @Param("grNo") String grNo,
            @Param("actor") String actor);

    List<AsnSummary> findAsnSummaries(@Param("poNos") List<String> poNos);
}
