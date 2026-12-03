package com.cookiegram;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Main entry point for the Cookiegram application.
 *
 * Enables Spring Boot and scheduled background tasks
 * for automatic payment reconciliation.
 *
 */
@SpringBootApplication
@EnableScheduling
public class CookiegramApplication {

    /**
     * Starts the Cookiegram application.
     *
     * @param args command-line arguments
     */
    public static void main(String[] args) {

        SpringApplication.run(
                CookiegramApplication.class, args);
    }
}
