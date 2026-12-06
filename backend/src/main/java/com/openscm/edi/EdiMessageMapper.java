package com.openscm.edi;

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

    /** RECEIVED -> PROCESSED; returns 0 when the message is in any other state. */
    int markProcessed(@Param("id") long id);

    /** RECEIVED -> FAILED with a reason; returns 0 when the message is in any other state. */
    int markFailed(@Param("id") long id, @Param("errorText") String errorText);

    /** Inbound 856 for the same PO and shipment that was accepted (RECEIVED/PROCESSED). */
    long countAcceptedAsn(@Param("poNo") String poNo, @Param("shipmentId") String shipmentId);

    Optional<EdiMessage> findById(@Param("id") long id);

    List<EdiMessage> findAll(
            @Param("poNo") String poNo,
            @Param("transactionSet") String transactionSet,
            @Param("limit") int limit,
            @Param("offset") int offset);

    long countAll(@Param("poNo") String poNo, @Param("transactionSet") String transactionSet);
}
