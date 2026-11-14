package com.openscm;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

/** Fails the build if one module reaches into another module's internals. */
class ModularityTests {

    @Test
    void verifiesModuleBoundaries() {
        ApplicationModules.of(OpenScmApplication.class).verify();
    }
}
