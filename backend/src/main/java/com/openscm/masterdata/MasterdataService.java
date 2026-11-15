package com.openscm.masterdata;

import java.util.Optional;

import org.springframework.stereotype.Service;

/** Public read-only facade for other modules to validate masterdata references. */
@Service
public class MasterdataService {

    private final SupplierMapper supplierMapper;
    private final PlantMapper plantMapper;
    private final ItemMapper itemMapper;

    MasterdataService(SupplierMapper supplierMapper, PlantMapper plantMapper, ItemMapper itemMapper) {
        this.supplierMapper = supplierMapper;
        this.plantMapper = plantMapper;
        this.itemMapper = itemMapper;
    }

    public Optional<Supplier> findActiveSupplier(String supplierCode) {
        return supplierMapper.findByCode(supplierCode).filter(Supplier::active);
    }

    public Optional<Plant> findActivePlant(String plantCode) {
        return plantMapper.findByCode(plantCode).filter(Plant::active);
    }

    public Optional<Item> findActiveItem(String itemCode) {
        return itemMapper.findByCode(itemCode).filter(Item::active);
    }
}
