package io.adhar.service.temporal;

import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * How this worker reaches the platform's Temporal ({@code adhar.temporal.*}),
 * filled from the {@code ADHAR_TEMPORAL_*} variables of the ConfigMap the
 * DurableWorker composes (design 0029 §6.5, §10.2). Empty on a laptop, where the
 * worker talks to the local development server in plaintext.
 *
 * <p>This package is what the planned {@code adhar-kit-temporal} module will
 * provide (design 0029 §10.2); until it exists the worker carries it itself.
 *
 * @param taskQueue the task queue the DurableWorker declares
 * @param tls       TLS to the frontend
 * @param oidc      the worker's Keycloak client
 */
@ConfigurationProperties("adhar.temporal")
public record PlatformTemporalProperties(String taskQueue, @DefaultValue Tls tls, @DefaultValue Oidc oidc) {

    /**
     * @param enabled    ADHAR_TEMPORAL_TLS
     * @param serverName ADHAR_TEMPORAL_TLS_SERVER_NAME: the name the frontend's certificate carries
     * @param caFile     ADHAR_TEMPORAL_CA_FILE: the platform's Temporal CA (ConfigMap adhar-temporal-ca)
     */
    public record Tls(@DefaultValue("false") boolean enabled, String serverName, String caFile) {
    }

    /**
     * @param tokenUrl         ADHAR_TEMPORAL_OIDC_TOKEN_URL: the realm's token endpoint
     * @param clientId         ADHAR_TEMPORAL_OIDC_CLIENT_ID: {@code temporal-w-<namespace>-<worker>}
     * @param clientSecretFile ADHAR_TEMPORAL_OIDC_CLIENT_SECRET_FILE: the mounted Secret {@code temporal-w-<worker>}
     */
    public record Oidc(String tokenUrl, String clientId, String clientSecretFile) {

        boolean anySet() {
            return has(tokenUrl) || has(clientId) || has(clientSecretFile);
        }

        boolean allSet() {
            return has(tokenUrl) && has(clientId) && has(clientSecretFile);
        }
    }

    /** True when the worker authenticates with a Keycloak token (on the platform). */
    public boolean authenticated() {
        return oidc.anySet();
    }

    /**
     * Refuses a configuration the worker must not run with, naming what is wrong:
     * a token sent without TLS, half an OIDC client, TLS without a CA, or the
     * interpreter's namespace (only the platform's interpreter may write
     * {@code <namespace>.adhar}; design 0029 D-36).
     *
     * @param namespace the Temporal namespace the worker polls ({@code spring.temporal.namespace})
     * @return every problem found; empty when the configuration is usable
     */
    public List<String> problems(String namespace) {
        List<String> problems = new ArrayList<>();
        if (!has(taskQueue)) {
            problems.add("adhar.temporal.task-queue (ADHAR_TEMPORAL_TASK_QUEUE) is empty");
        }
        if (namespace != null && namespace.endsWith(".adhar")) {
            problems.add("namespace " + namespace + " belongs to the platform's interpreter; a worker polls the namespace without .adhar");
        }
        if (oidc.anySet() && !oidc.allSet()) {
            problems.add("ADHAR_TEMPORAL_OIDC_TOKEN_URL, ADHAR_TEMPORAL_OIDC_CLIENT_ID and ADHAR_TEMPORAL_OIDC_CLIENT_SECRET_FILE go together; set all three or none");
        }
        if (oidc.anySet() && !tls.enabled()) {
            problems.add("a token must never cross the network in clear text: set ADHAR_TEMPORAL_TLS=true with ADHAR_TEMPORAL_CA_FILE");
        }
        if (tls.enabled() && !has(tls.caFile())) {
            problems.add("ADHAR_TEMPORAL_TLS is on but ADHAR_TEMPORAL_CA_FILE is empty: the frontend's certificate cannot be verified");
        }
        return problems;
    }

    static boolean has(String s) {
        return s != null && !s.isBlank();
    }
}
