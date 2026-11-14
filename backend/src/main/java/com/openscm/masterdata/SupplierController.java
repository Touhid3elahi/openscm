package com.openscm.masterdata;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/masterdata/suppliers")
class SupplierController {

    private final SupplierMapper supplierMapper;

    SupplierController(SupplierMapper supplierMapper) {
        this.supplierMapper = supplierMapper;
    }

    @GetMapping
    List<Supplier> list() {
        return supplierMapper.findAll();
    }

    @GetMapping("/{supplierCode}")
    ResponseEntity<Supplier> get(@PathVariable String supplierCode) {
        return ResponseEntity.of(supplierMapper.findByCode(supplierCode));
    }
}
