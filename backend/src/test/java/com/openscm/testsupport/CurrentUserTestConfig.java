package com.openscm.testsupport;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/** Import to replace the default "system" actor with a {@link MutableCurrentUserProvider}. */
@TestConfiguration
public class CurrentUserTestConfig {

    @Bean
    @Primary
    public MutableCurrentUserProvider mutableCurrentUserProvider() {
        return new MutableCurrentUserProvider();
    }
}
