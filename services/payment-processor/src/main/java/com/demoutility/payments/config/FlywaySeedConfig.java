package com.demoutility.payments.config;

import org.flywaydb.core.api.Location;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.flyway.FlywayConfigurationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** SEED=true adds the sample data (db/seed); never on in a real environment (database.md, "Seed"). */
@Configuration
public class FlywaySeedConfig {

    @Bean
    FlywayConfigurationCustomizer seedLocation(@Value("${demo.seed}") boolean seed) {
        return config -> {
            if (seed) {
                config.locations(new Location("classpath:db/migration"), new Location("classpath:db/seed"));
            }
        };
    }
}
