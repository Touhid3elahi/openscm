package com.openscm.masterdata;

import java.util.List;
import java.util.Optional;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** SQL lives in resources/mapper/masterdata/PlantMapper.xml */
@Mapper
interface PlantMapper {

    List<Plant> findAll(@Param("query") String query);

    Optional<Plant> findByCode(@Param("plantCode") String plantCode);

    void insert(
            @Param("plantCode") String plantCode,
            @Param("name") String name,
            @Param("address") String address,
            @Param("active") boolean active);

    int update(
            @Param("plantCode") String plantCode,
            @Param("name") String name,
            @Param("address") String address,
            @Param("active") boolean active);
}
