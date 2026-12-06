package com.openscm.shipping;

/** Invalid state transition, concurrent modification or PO not shippable: 409 with a code. */
class ShipmentStateException extends RuntimeException {

    static final String SHIPMENT_STATE = "SHIPMENT_STATE";
    static final String SHIPMENT_CONFLICT = "SHIPMENT_CONFLICT";
    static final String SHIPMENT_RECEIVED = "SHIPMENT_RECEIVED";
    static final String PO_NOT_SHIPPABLE = "PO_NOT_SHIPPABLE";

    private final String code;

    ShipmentStateException(String message, String code) {
        super(message);
        this.code = code;
    }

    String getCode() {
        return code;
    }
}
