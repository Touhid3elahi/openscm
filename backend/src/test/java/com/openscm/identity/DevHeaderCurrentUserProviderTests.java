package com.openscm.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;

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
    void fallsBackToSystemWhenHeaderMissing() {
        MockHttpServletRequest request = new MockHttpServletRequest();

        assertEquals("system", new DevHeaderCurrentUserProvider(request).currentUser());
    }
}
