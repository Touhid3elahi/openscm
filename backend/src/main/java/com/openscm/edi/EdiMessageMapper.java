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
            @Param("payload") String payload);

    Optional<EdiMessage> findById(@Param("id") long id);

    List<EdiMessage> findAll(
            @Param("poNo") String poNo,
            @Param("transactionSet") String transactionSet,
            @Param("limit") int limit,
            @Param("offset") int offset);

    long countAll(@Param("poNo") String poNo, @Param("transactionSet") String transactionSet);
}
