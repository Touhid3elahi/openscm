package com.openscm.identity;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Default implementation until Keycloak authentication (#5) is wired in. */
@Component
@Profile("!dev")
class DefaultCurrentUserProvider implements CurrentUserProvider {

    @Override
    public String currentUser() {
        return "system";
    }
}
