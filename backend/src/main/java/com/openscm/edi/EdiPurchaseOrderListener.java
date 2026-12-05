package com.openscm.edi;

import com.openscm.purchasing.PurchaseOrderApproved;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/** Creates the outbound 850 once for every approval of a purchase order. */
@Component
class EdiPurchaseOrderListener {

    private final EdiMessageService service;

    EdiPurchaseOrderListener(EdiMessageService service) {
        this.service = service;
    }

    @ApplicationModuleListener
    void on(PurchaseOrderApproved event) {
        service.generate850(event.poNo());
    }
}
