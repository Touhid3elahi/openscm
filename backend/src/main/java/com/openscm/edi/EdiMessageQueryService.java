package com.openscm.edi;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
class EdiMessageQueryService implements EdiMessageQuery {

    private final EdiMessageMapper mapper;

    EdiMessageQueryService(EdiMessageMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public List<EdiMessageCount> countByTypeAndStatusSince(LocalDateTime since) {
        return mapper.countByTypeAndStatusSince(since);
    }
}
