package com.bprr.lms.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Uses Testcontainers PostgreSQL by default (CI). If TEST_DB_URL is set (e.g. environments without Docker),
 * the given database is used instead; it is cleaned and migrated by Flyway at startup.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestDatabase {
    private static PostgreSQLContainer container;

    @Bean
    DynamicPropertyRegistrar databaseProperties() {
        String url = System.getenv("TEST_DB_URL");
        if (url != null && !url.isBlank()) {
            return registry -> {
                registry.add("spring.datasource.url", () -> url);
                registry.add("spring.datasource.username", () -> System.getenv().getOrDefault("TEST_DB_USERNAME", "lms"));
                registry.add("spring.datasource.password", () -> System.getenv().getOrDefault("TEST_DB_PASSWORD", "lms"));
                registry.add("spring.flyway.clean-on-validation-error", () -> "true");
            };
        }
        synchronized (TestDatabase.class) {
            if (container == null) {
                container = new PostgreSQLContainer("postgres:17-alpine");
                container.start();
            }
        }
        return registry -> {
            registry.add("spring.datasource.url", container::getJdbcUrl);
            registry.add("spring.datasource.username", container::getUsername);
            registry.add("spring.datasource.password", container::getPassword);
        };
    }
}
