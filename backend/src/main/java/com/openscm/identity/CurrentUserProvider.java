package com.openscm.identity;

import java.util.Optional;

/** Provides the identifier of the currently authenticated user. */
public interface CurrentUserProvider {

    String currentUser();

    /**
     * Supplier code a supplier (portal) user is restricted to; empty for internal users, who see every supplier.
     * Modules use it to scope what the user can read (purchase orders, shipments) in the backend, not only in the UI.
     */
    default Optional<String> currentSupplierCode() {
        return Optional.empty();
    }
}
