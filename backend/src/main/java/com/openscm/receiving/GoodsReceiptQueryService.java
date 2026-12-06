package com.openscm.receiving;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
class GoodsReceiptQueryService implements GoodsReceiptQuery {

    /** Oracle allows at most 1000 expressions in an IN list. */
    private static final int IN_LIST_CHUNK = 500;

    private final GoodsReceiptMapper mapper;
    private final ExpectedReceiptMapper expectedReceiptMapper;

    GoodsReceiptQueryService(GoodsReceiptMapper mapper, ExpectedReceiptMapper expectedReceiptMapper) {
        this.mapper = mapper;
        this.expectedReceiptMapper = expectedReceiptMapper;
    }

    @Override
    public Map<Integer, BigDecimal> receivedQtyByPoLine(String poNo) {
        Map<Integer, BigDecimal> received = new HashMap<>();
        for (ReceivedQuantity q : mapper.sumReceivedByPoNo(poNo)) {
            received.put(q.poLineNo(), q.receivedQty());
        }
        return received;
    }

    @Override
    public int receiptCount(String poNo) {
        return Math.toIntExact(mapper.countAll(poNo));
    }

    @Override
    public List<String> receivedShipmentNos(String poNo) {
        return expectedReceiptMapper.findConfirmedPortalShipmentNos(poNo);
    }

    @Override
    public List<ReceiptSummary> receiptsForPoNos(Collection<String> poNos) {
        return inChunks(poNos, mapper::findReceiptSummaries);
    }

    @Override
    public List<AsnSummary> asnsForPoNos(Collection<String> poNos) {
        return inChunks(poNos, expectedReceiptMapper::findAsnSummaries);
    }

    private static <T> List<T> inChunks(Collection<String> poNos, Function<List<String>, List<T>> query) {
        List<String> distinct = poNos.stream().distinct().toList();
        List<T> result = new ArrayList<>();
        for (int i = 0; i < distinct.size(); i += IN_LIST_CHUNK) {
            result.addAll(query.apply(distinct.subList(i, Math.min(i + IN_LIST_CHUNK, distinct.size()))));
        }
        return result;
    }
}
