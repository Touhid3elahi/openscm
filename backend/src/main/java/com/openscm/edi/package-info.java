/**
 * EDI module: generates outbound X12 850 (Purchase Order) messages from approved purchase orders, accepts inbound
 * X12 856 (ASN) files (validated here, handed to receiving via the AsnReceived event) and X12 810 (invoice) files
 * (handed to the invoice module via InvoiceReceivedViaEdi; envelope parsing shared in X12Envelope), answers every
 * readable inbound 856/810 with an outbound X12 997 once it reached its final state, and serves the stored messages. The X12 writer is pure Java; purchasing and masterdata are read through
 * their public APIs only.
 */
package com.openscm.edi;
