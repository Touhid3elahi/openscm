package com.openscm.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

class DevHeaderCurrentUserProviderTests {

    @Test
    void returnsAllowedDemoUserFromHeader() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(DevHeaderCurrentUserProvider.HEADER_NAME, "approver1");

        assertEquals("approver1", new DevHeaderCurrentUserProvider(request).currentUser());
    }

    @Test
    void fallsBackToSystemForUnknownUser() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(DevHeaderCurrentUserProvider.HEADER_NAME, "someone-else");

        assertEquals("system", new DevHeaderCurrentUserProvider(request).currentUser());
    }

    @Test
    void supplierUserIsLinkedToItsSupplier() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(DevHeaderCurrentUserProvider.HEADER_NAME, "supplier1");

        DevHeaderCurrentUserProvider provider = new DevHeaderCurrentUserProvider(request);
        assertEquals("supplier1", provider.currentUser());
        assertEquals(Optional.of("SUP001"), provider.currentSupplierCode());
    }

    @Test
    void internalUsersAreNotSupplierScoped() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(DevHeaderCurrentUserProvider.HEADER_NAME, "buyer1");

        assertEquals(Optional.empty(), new DevHeaderCurrentUserProvider(request).currentSupplierCode());
        assertEquals(Optional.empty(), new DevHeaderCurrentUserProvider(new MockHttpServletRequest()).currentSupplierCode());
    }

    @Test
    void fallsBackToSystemWhenHeaderMissing() {
        MockHttpServletRequest request = new MockHttpServletRequest();

        assertEquals("system", new DevHeaderCurrentUserProvider(request).currentUser());
    }
}
