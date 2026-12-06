package com.openscm.receiving;

import com.openscm.events.ShipmentCancelled;
import com.openscm.events.ShipmentConfirmed;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Portal path of the expected receipt: a confirmed supplier shipment creates the same expected receipt as an inbound
 * EDI 856 (source PORTAL), a cancelled one cancels it. Asynchronous, after the shipping transaction commits.
 */
@Component
class ShipmentReceivingListener {

    private final ExpectedReceiptService service;

    ShipmentReceivingListener(ExpectedReceiptService service) {
        this.service = service;
    }

    @ApplicationModuleListener
    void on(ShipmentConfirmed event) {
        service.createFromShipment(event);
    }

    @ApplicationModuleListener
    void on(ShipmentCancelled event) {
        service.cancelFromShipment(event);
    }
}
