package com.openscm.identity;

import org.springframework.stereotype.Component;

/** Default implementation until Keycloak authentication (#5) is wired in. */
@Component
class DefaultCurrentUserProvider implements CurrentUserProvider {

    @Override
    public String currentUser() {
        return "system";
    }
}
