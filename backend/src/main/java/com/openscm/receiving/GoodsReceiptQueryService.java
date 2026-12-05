package com.openscm.receiving;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
class GoodsReceiptQueryService implements GoodsReceiptQuery {

    private final GoodsReceiptMapper mapper;

    GoodsReceiptQueryService(GoodsReceiptMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public Map<Integer, BigDecimal> receivedQtyByPoLine(String poNo) {
        Map<Integer, BigDecimal> received = new HashMap<>();
        for (ReceivedQuantity q : mapper.sumReceivedByPoNo(poNo)) {
            received.put(q.poLineNo(), q.receivedQty());
        }
        return received;
    }
}
