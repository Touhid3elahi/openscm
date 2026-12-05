/**
 * EDI module: generates outbound X12 messages (850 Purchase Order) from approved purchase orders and
 * serves the stored messages. The X12 writer is pure Java; purchasing and masterdata are read through
 * their public APIs only.
 */
package com.openscm.edi;
