package com.openscm.invoice;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
class InvoiceQueryService implements InvoiceQuery {

    /** Oracle allows at most 1000 expressions in an IN list. */
    private static final int IN_LIST_CHUNK = 500;

    private final InvoiceMapper mapper;

    InvoiceQueryService(InvoiceMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public boolean existsInvoiceNo(String supplierCode, String invoiceNo) {
        return mapper.countByInvoiceNo(supplierCode, invoiceNo) > 0;
    }

    @Override
    public List<InvoiceSummary> invoicesForPoNos(Collection<String> poNos) {
        List<String> distinct = poNos.stream().distinct().toList();
        List<InvoiceSummary> result = new ArrayList<>();
        for (int i = 0; i < distinct.size(); i += IN_LIST_CHUNK) {
            result.addAll(mapper.findSummariesByPoNos(distinct.subList(i, Math.min(i + IN_LIST_CHUNK, distinct.size()))));
        }
        return result;
    }

    @Override
    public List<InvoiceStatusCount> countByStatus() {
        return mapper.countByStatus();
    }
}
