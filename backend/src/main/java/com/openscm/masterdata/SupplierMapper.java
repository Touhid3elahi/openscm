package com.openscm.masterdata;

import java.util.List;
import java.util.Optional;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** SQL lives in resources/mapper/masterdata/SupplierMapper.xml */
@Mapper
interface SupplierMapper {

    List<Supplier> findAll();

    Optional<Supplier> findByCode(@Param("supplierCode") String supplierCode);
}
