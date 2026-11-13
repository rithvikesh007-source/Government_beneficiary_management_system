package com.gsbms;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Entry point for the Government Scheme Beneficiary Management System (GSBMS).
 *
 * <p>Academic prototype. All beneficiary, scheme and staff data is fictional.
 * This application is not affiliated with, endorsed by, or connected to any
 * government body or database.</p>
 *
 * <p>{@link UserDetailsServiceAutoConfiguration} is excluded until Phase 3,
 * which introduces the real database-backed user directory. This prevents
 * Spring Boot from creating an in-memory default account.</p>
 */
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
@ConfigurationPropertiesScan
public class GsbmsApplication {

    public static void main(String[] args) {
        SpringApplication.run(GsbmsApplication.class, args);
    }
}