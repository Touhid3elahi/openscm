package com.openscm.invoice;

import com.openscm.events.InvoiceReceivedViaEdi;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Creates the supplier invoice for every accepted inbound 810 (asynchronous, after the edi transaction commits).
 * Domain failures are reported as EdiInvoiceFailed; a republished event for a message that already has its invoice
 * is skipped. An unexpected exception leaves the publication incomplete so it is republished on restart.
 */
@Component
class EdiInvoiceListener {

    private final InvoiceService service;

    EdiInvoiceListener(InvoiceService service) {
        this.service = service;
    }

    @ApplicationModuleListener
    void on(InvoiceReceivedViaEdi event) {
        service.createFromEdi(event);
    }
}
