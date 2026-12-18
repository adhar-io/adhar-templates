package io.adhar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URL;

import org.junit.jupiter.api.Test;

import com.intuit.karate.Results;
import com.intuit.karate.junit5.Karate;

import io.quarkus.test.common.http.TestHTTPResource;
{%- if values.withTemporal %}
import io.quarkus.test.common.WithTestResource;
{%- endif %}
import io.quarkus.test.junit.QuarkusIntegrationTest;
{%- if values.withAuth %}
import io.quarkus.test.keycloak.client.KeycloakTestClient;
{%- endif %}

/**
 * API integration tests: the Karate features in {@code src/test/resources/karate}
 * run against the packaged application, which {@code @QuarkusIntegrationTest}
 * launches from {@code target/} on a free port. It launches it with the test's
 * configuration, not the Rollout's environment: {@link RolloutEnvIT} covers that.
{%- if values.withDatabase or values.withCache or values.withKafka or values.withAuth %}
 * Quarkus Dev Services start what it needs (Testcontainers containers:
{%- if values.withDatabase %} PostgreSQL,{% endif %}
{%- if values.withCache %} Valkey,{% endif %}
{%- if values.withKafka %} Kafka,{% endif %}
{%- if values.withAuth %} Keycloak,{% endif %}) and hand the launched
 * application their connection settings.
{%- endif %}
{%- if values.withTemporal %} The Temporal client talks to the SDK's
 * in-process test server ({@link TemporalTestServer}), so the tests need no
 * Temporal of their own.
{%- endif %}
 *
 * <p>Run with {@code mvn verify} — failsafe picks up {@code *IT} classes, so
 * {@code mvn test} stays a fast unit-test run.
{%- if values.withDatabase or values.withCache or values.withKafka or values.withAuth %} Needs a Docker API: a local Docker or
 * Podman socket, or in CI a kubedock sidecar
 * ({@code DOCKER_HOST=tcp://127.0.0.1:2475}, {@code TESTCONTAINERS_RYUK_DISABLED=true}).
 * kubedock runs each container as a Kubernetes pod, so containers must not rely
 * on host bind mounts, privileged mode, Docker-in-Docker or container networks
 * and aliases: every image is a public one with an explicit tag
 * ({@code quarkus.*.devservices.image-name}), reached through the host and
 * mapped port Testcontainers reports.
{%- else %} It starts no containers.
{%- endif %}
{%- if values.withAuth %}
 *
 * <p>The service requires a Keycloak JWT. Dev Services start a Keycloak with a
 * realm of its own, and {@link KeycloakTestClient} asks it for a real access
 * token, so requests go through the application's real validation path.
{%- endif %}
 */
@QuarkusIntegrationTest
{%- if values.withTemporal %}
@WithTestResource(TemporalTestServer.class)
{%- endif %}
class ApiIT {

    @TestHTTPResource("/")
    URL url;
{%- if values.withAuth %}

    /** Pointed at the Dev Services Keycloak by Quarkus (DevServicesContext.ContextAware). */
    KeycloakTestClient keycloak = new KeycloakTestClient();
{%- endif %}

    @Test
    void api() {
        String baseUrl = url.toString().replaceAll("/$", "");
        Results results = Karate.run("classpath:karate")
                .systemProperty("baseUrl", baseUrl)
{%- if values.withAuth %}
                .systemProperty("token", keycloak.getAccessToken("alice"))
{%- endif %}
                .outputCucumberJson(false)
                .parallel(1);
        assertEquals(0, results.getFailCount(), results.getErrorMessages());
        assertTrue(results.getScenariosPassed() > 0, "no scenarios ran");
    }
}
