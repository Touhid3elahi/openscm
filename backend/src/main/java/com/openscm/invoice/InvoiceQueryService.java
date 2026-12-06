package com.openscm.invoice;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
class InvoiceQueryService implements InvoiceQuery {

    private final InvoiceMapper mapper;

    InvoiceQueryService(InvoiceMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public boolean existsInvoiceNo(String supplierCode, String invoiceNo) {
        return mapper.countByInvoiceNo(supplierCode, invoiceNo) > 0;
    }
}
