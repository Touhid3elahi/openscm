package com.openscm.identity;

import java.util.Map;
import java.util.Optional;
import java.util.Set;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Demo-only "who am I" provider for the {@code dev} profile, used until Keycloak authentication
 * (#5) is wired in. Reads the {@value #HEADER_NAME} header sent by the frontend's demo user
 * switcher so approval rules (e.g. approver != creator) can be exercised without real auth.
 * {@code supplier1} is a supplier portal user linked to supplier {@code SUP001}.
 */
@Component
@Profile("dev")
class DevHeaderCurrentUserProvider implements CurrentUserProvider {

    static final String HEADER_NAME = "X-Demo-User";

    private static final Map<String, String> SUPPLIER_USERS = Map.of("supplier1", "SUP001");

    private static final Set<String> ALLOWED_USERS = Set.of("buyer1", "buyer2", "approver1", "supplier1");

    private final HttpServletRequest request;

    DevHeaderCurrentUserProvider(HttpServletRequest request) {
        this.request = request;
    }

    @Override
    public String currentUser() {
        String header = request.getHeader(HEADER_NAME);
        if (header != null) {
            String trimmed = header.trim();
            if (ALLOWED_USERS.contains(trimmed)) {
                return trimmed;
            }
        }
        return "system";
    }

    @Override
    public Optional<String> currentSupplierCode() {
        return Optional.ofNullable(SUPPLIER_USERS.get(currentUser()));
    }
}
