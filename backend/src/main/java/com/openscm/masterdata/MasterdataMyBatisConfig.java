package com.openscm.masterdata;

import java.util.Properties;

import org.apache.ibatis.mapping.DatabaseIdProvider;
import org.apache.ibatis.mapping.VendorDatabaseIdProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class MasterdataMyBatisConfig {

    @Bean
    DatabaseIdProvider databaseIdProvider() {
        var provider = new VendorDatabaseIdProvider();
        var properties = new Properties();
        properties.setProperty("PostgreSQL", "postgres");
        properties.setProperty("Oracle", "oracle");
        properties.setProperty("H2", "oracle");
        provider.setProperties(properties);
        return provider;
    }
}
