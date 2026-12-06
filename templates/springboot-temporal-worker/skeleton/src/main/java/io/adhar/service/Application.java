package io.adhar.service;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * A Temporal worker. The Temporal Spring Boot starter registers every
 * {@code @WorkflowImpl} and {@code @ActivityImpl} under {@code io.adhar.service.orders}
 * on the task queue {@code adhar.temporal.task-queue} and starts polling once the
 * context is up; {@code io.adhar.service.temporal} connects it to the platform's
 * Temporal with TLS and the worker's own Keycloak token.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class Application {
    public static void main(String[] args) {
        SpringApplication.run(Application.class, args);
    }
}
