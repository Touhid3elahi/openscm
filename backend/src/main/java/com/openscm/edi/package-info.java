/**
 * EDI module: generates outbound X12 850 (Purchase Order) messages from approved purchase orders, accepts inbound
 * X12 856 (ASN) files (validated here, handed to receiving via the AsnReceived event) and
 * serves the stored messages. The X12 writer is pure Java; purchasing and masterdata are read through
 * their public APIs only.
 */
package com.openscm.edi;
