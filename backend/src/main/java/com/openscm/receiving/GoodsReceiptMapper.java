package com.openscm.receiving;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** SQL lives in resources/mapper/receiving/GoodsReceiptMapper.xml */
@Mapper
interface GoodsReceiptMapper {

    long nextReceiptId();

    long nextGrNoSeq();

    void insertReceipt(
            @Param("id") long id,
            @Param("grNo") String grNo,
            @Param("poNo") String poNo,
            @Param("receivedDate") LocalDate receivedDate,
            @Param("receivedBy") String receivedBy,
            @Param("remarks") String remarks);

    void insertLine(
            @Param("grId") long grId,
            @Param("poLineNo") int poLineNo,
            @Param("itemCode") String itemCode,
            @Param("receivedQty") BigDecimal receivedQty);

    Optional<GoodsReceipt> findByGrNo(@Param("grNo") String grNo);

    List<GoodsReceiptLine> findLinesByGrId(@Param("grId") long grId);

    List<GoodsReceipt> findAll(
            @Param("poNo") String poNo,
            @Param("limit") int limit,
            @Param("offset") int offset);

    long countAll(@Param("poNo") String poNo);

    List<ReceivedQuantity> sumReceivedByPoNo(@Param("poNo") String poNo);

    List<ReceiptSummary> findReceiptSummaries(@Param("poNos") List<String> poNos);
}
