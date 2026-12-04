package com.openscm.testsupport;

import com.openscm.identity.CurrentUserProvider;

/**
 * Test-only {@link CurrentUserProvider} whose identity can be switched per test.
 * Used to exercise rules that depend on "who is acting now" (e.g. approver != creator)
 * until Keycloak authentication (#5) is wired in.
 */
public class MutableCurrentUserProvider implements CurrentUserProvider {

    private volatile String user = "system";

    public void actAs(String user) {
        this.user = user;
    }

    @Override
    public String currentUser() {
        return user;
    }
}
