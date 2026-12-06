package com.openscm.receiving;

import com.openscm.events.AsnReceived;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Creates the expected receipt for every accepted ASN (asynchronous, after the edi transaction commits).
 * An unexpected exception leaves the event publication incomplete so it is republished on restart.
 */
@Component
class AsnReceivedListener {

    private final ExpectedReceiptService service;

    AsnReceivedListener(ExpectedReceiptService service) {
        this.service = service;
    }

    @ApplicationModuleListener
    void on(AsnReceived event) {
        service.createFromAsn(event);
    }
}
