package com.openscm.receiving;

/**
 * Read-only summary of one accepted inbound ASN (expected receipt) for reporting: number of ASN lines and how many
 * of them were flagged {@code EXCEPTION} by the ASN check.
 */
public record AsnSummary(String poNo, String shipmentId, int lineCount, int exceptionLineCount) {
}
