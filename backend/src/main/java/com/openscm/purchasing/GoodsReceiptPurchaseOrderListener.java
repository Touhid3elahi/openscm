package com.openscm.purchasing;

import java.time.Instant;

import com.openscm.events.GoodsReceiptPosted;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/** Moves a Purchase Order to PARTIALLY_RECEIVED / RECEIVED when goods receipts are posted. */
@Component
class GoodsReceiptPurchaseOrderListener {

    private final PurchaseOrderMapper mapper;
    private final ApplicationEventPublisher eventPublisher;

    GoodsReceiptPurchaseOrderListener(PurchaseOrderMapper mapper, ApplicationEventPublisher eventPublisher) {
        this.mapper = mapper;
        this.eventPublisher = eventPublisher;
    }

    @ApplicationModuleListener
    void on(GoodsReceiptPosted event) {
        PurchaseOrder po = mapper.findByPoNo(event.poNo()).orElse(null);
        if (po == null) {
            return;
        }
        PurchaseOrderStatus target = event.fullyReceived()
                ? PurchaseOrderStatus.RECEIVED
                : PurchaseOrderStatus.PARTIALLY_RECEIVED;

        // Guarded in SQL so a late-arriving partial event can never move a RECEIVED order backwards.
        if (mapper.applyReceiptStatus(po.id(), target, event.actor()) > 0) {
            eventPublisher.publishEvent(new PurchaseOrderReceiptStatusChanged(
                    po.id(), po.poNo(), po.status(), target, event.grNo(), event.actor(), Instant.now()));
        }
    }
}
