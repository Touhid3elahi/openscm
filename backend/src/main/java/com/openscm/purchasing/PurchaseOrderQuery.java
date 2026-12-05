package com.openscm.purchasing;

import java.util.Optional;

/** Public read API of the purchasing module for use by other modules. */
public interface PurchaseOrderQuery {

    Optional<PurchaseOrderSnapshot> findByPoNo(String poNo);
}
