package com.openscm.masterdata;

import java.util.List;
import java.util.Optional;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** SQL lives in resources/mapper/masterdata/ItemMapper.xml */
@Mapper
interface ItemMapper {

    List<Item> findAll(@Param("query") String query);

    Optional<Item> findByCode(@Param("itemCode") String itemCode);

    void insert(
            @Param("itemCode") String itemCode,
            @Param("name") String name,
            @Param("unitOfMeasure") String unitOfMeasure,
            @Param("packagingType") PackagingType packagingType,
            @Param("active") boolean active);

    int update(
            @Param("itemCode") String itemCode,
            @Param("name") String name,
            @Param("unitOfMeasure") String unitOfMeasure,
            @Param("packagingType") PackagingType packagingType,
            @Param("active") boolean active);
}
