package com.openscm.shipping;

import java.util.List;

/** Packing rule or reference violation (unknown PO/line, wrong package structure): 422 PACKING_INVALID. */
class ShipmentValidationException extends RuntimeException {

    static final String CODE = "PACKING_INVALID";

    private final List<String> errors;

    ShipmentValidationException(List<String> errors) {
        super("Shipment validation failed: " + String.join("; ", errors));
        this.errors = List.copyOf(errors);
    }

    List<String> getErrors() {
        return errors;
    }
}
