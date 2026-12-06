package com.openscm.shipping;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** SQL lives in resources/mapper/shipping/ShipmentMapper.xml */
@Mapper
interface ShipmentMapper {

    long nextShipmentId();

    long nextShipmentNoSeq();

    long nextPackageId();

    void insertShipment(
            @Param("id") long id,
            @Param("shipmentNo") String shipmentNo,
            @Param("supplierCode") String supplierCode,
            @Param("poNo") String poNo,
            @Param("shipToPlantCode") String shipToPlantCode,
            @Param("shipDate") LocalDate shipDate,
            @Param("carrier") String carrier,
            @Param("trackingNo") String trackingNo,
            @Param("eta") LocalDate eta,
            @Param("actor") String actor);

    void insertPackage(
            @Param("id") long id,
            @Param("shipmentId") long shipmentId,
            @Param("packageNo") String packageNo,
            @Param("packageType") PackageType packageType,
            @Param("parentPackageId") Long parentPackageId);

    void insertLine(
            @Param("packageId") long packageId,
            @Param("poLineNo") int poLineNo,
            @Param("itemCode") String itemCode,
            @Param("qty") BigDecimal qty);

    Optional<Shipment> findById(@Param("id") long id);

    List<ShipmentPackage> findPackages(@Param("shipmentId") long shipmentId);

    Optional<ShipmentPackage> findPackage(@Param("id") long id);

    List<ShipmentPackageLine> findLinesByShipment(@Param("shipmentId") long shipmentId);

    long countAll(
            @Param("supplierCode") String supplierCode,
            @Param("poNo") String poNo,
            @Param("status") ShipmentStatus status);

    List<ShipmentSummary> findAll(
            @Param("supplierCode") String supplierCode,
            @Param("poNo") String poNo,
            @Param("status") ShipmentStatus status,
            @Param("limit") int limit,
            @Param("offset") int offset);

    /** Packed quantity per shipment and PO line over the order's CONFIRMED shipments. */
    List<ShippedQuantity> findConfirmedQtyByPoNo(@Param("poNo") String poNo);

    /** Header edit, guarded by DRAFT status and version. */
    int updateHeader(
            @Param("id") long id,
            @Param("version") int version,
            @Param("shipDate") LocalDate shipDate,
            @Param("carrier") String carrier,
            @Param("trackingNo") String trackingNo,
            @Param("eta") LocalDate eta,
            @Param("actor") String actor);

    /** Bumps the version of a DRAFT shipment whose packages change (optimistic lock). */
    int touchDraft(@Param("id") long id, @Param("version") int version, @Param("actor") String actor);

    int confirm(
            @Param("id") long id,
            @Param("version") int version,
            @Param("receiptsAtConfirm") int receiptsAtConfirm,
            @Param("actor") String actor);

    int cancel(
            @Param("id") long id,
            @Param("version") int version,
            @Param("fromStatus") ShipmentStatus fromStatus,
            @Param("actor") String actor);

    void detachChildren(@Param("parentPackageId") long parentPackageId);

    void deletePackage(@Param("id") long id);

    int incrementPrintCount(@Param("id") long id);

    int findPrintCount(@Param("id") long id);
}
