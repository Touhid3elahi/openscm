package com.openscm.purchasing;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
class PurchaseOrderQueryService implements PurchaseOrderQuery {

    private final PurchaseOrderMapper mapper;

    PurchaseOrderQueryService(PurchaseOrderMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public Optional<PurchaseOrderSnapshot> findByPoNo(String poNo) {
        return mapper.findByPoNo(poNo).map(header -> {
            List<PurchaseOrderSnapshot.Line> lines = mapper.findLinesByPoId(header.id()).stream()
                    .map(l -> new PurchaseOrderSnapshot.Line(l.lineNo(), l.itemCode(), l.quantity()))
                    .toList();
            return new PurchaseOrderSnapshot(
                    header.poNo(), header.status(), header.supplierCode(), header.plantCode(), lines);
        });
    }
}
