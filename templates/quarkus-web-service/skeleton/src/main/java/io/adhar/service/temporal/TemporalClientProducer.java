{%- if values.withTemporal %}
package io.adhar.service.temporal;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.util.Collection;
import java.util.Optional;

import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Disposes;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;

import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowClientOptions;
import io.temporal.serviceclient.SimpleSslContextBuilder;
import io.temporal.serviceclient.WorkflowServiceStubs;
import io.temporal.serviceclient.WorkflowServiceStubsOptions;

/**
 * This service's Temporal CLIENT (design 0029 §10.3): it starts, signals and
 * queries workflows that a worker runs, and polls no task queue itself.
 *
 * <p>The connection is the one the platform composes for the service from
 * {@code deploy/base/durableworker.yaml}: ConfigMap {@code <name>-temporal}, which
 * the Rollout {@code envFrom}s, carries {@code ADHAR_TEMPORAL_*} — the same
 * contract adhar-kit-temporal reads in the Spring services. MicroProfile Config
 * reads each variable as the property named here ({@code ADHAR_TEMPORAL_CA_FILE}
 * is {@code adhar.temporal.ca-file}):
 * <ul>
 *   <li>{@code ADDRESS}, {@code NAMESPACE} — the frontend and this environment's namespace;</li>
 *   <li>{@code TLS}, {@code TLS_SERVER_NAME}, {@code CA_FILE} — TLS verified against the
 *       platform's Temporal CA (mounted by the Rollout) and the name its certificate carries;</li>
 *   <li>{@code OIDC_TOKEN_URL}, {@code OIDC_CLIENT_ID}, {@code OIDC_CLIENT_SECRET_FILE} — this
 *       service's Keycloak client, whose token goes with every call ({@link ClientCredentialsTokens}).</li>
 * </ul>
 * With none of them set it connects, plaintext and unauthenticated, to a local
 * development server on {@code localhost:7233} ({@code docker compose up -d}).
 * The connection is lazy: the service starts whether or not Temporal is up, and
 * {@link TemporalHealthCheck} reports it on /q/health/ready.
 */
@ApplicationScoped
public class TemporalClientProducer {

    private static final Logger LOG = Logger.getLogger(TemporalClientProducer.class);

    @ConfigProperty(name = "adhar.temporal.address", defaultValue = "localhost:7233")
    String address;

    @ConfigProperty(name = "adhar.temporal.namespace", defaultValue = "default")
    String namespace;

    @ConfigProperty(name = "adhar.temporal.tls", defaultValue = "false")
    boolean tls;

    @ConfigProperty(name = "adhar.temporal.tls-server-name")
    Optional<String> tlsServerName;

    @ConfigProperty(name = "adhar.temporal.ca-file")
    Optional<String> caFile;

    @ConfigProperty(name = "adhar.temporal.oidc.token-url")
    Optional<String> tokenUrl;

    @ConfigProperty(name = "adhar.temporal.oidc.client-id")
    Optional<String> clientId;

    @ConfigProperty(name = "adhar.temporal.oidc.client-secret-file")
    Optional<String> clientSecretFile;

    @Produces
    @Singleton
    WorkflowServiceStubs workflowServiceStubs() {
        WorkflowServiceStubsOptions.Builder options = WorkflowServiceStubsOptions.newBuilder()
                .setTarget(address)
                .setEnableHttps(tls);
        if (tls) {
            try {
                var ssl = SimpleSslContextBuilder.noKeyOrCertChain();
                if (caFile.isPresent()) {
                    ssl.setTrustManager(trustManager(Path.of(caFile.get())));
                }
                options.setSslContext(ssl.build());
            } catch (IOException | GeneralSecurityException e) {
                throw new IllegalStateException("cannot build TLS to Temporal from " + caFile.orElse("the JDK's CAs")
                        + ": " + e.getMessage(), e);
            }
            tlsServerName.filter(s -> !s.isBlank())
                    .ifPresent(name -> options.setChannelInitializer(channel -> channel.overrideAuthority(name)));
        }
        if (tokenUrl.isPresent() && clientId.isPresent() && clientSecretFile.isPresent()) {
            options.addApiKey(new ClientCredentialsTokens(tokenUrl.get(), clientId.get(), Path.of(clientSecretFile.get())));
        } else if (!tls) {
            LOG.warnf("Temporal at %s: plaintext and unauthenticated - local development only (no ADHAR_TEMPORAL_* environment)",
                    address);
        }
        return WorkflowServiceStubs.newServiceStubs(options.build());
    }

    void close(@Disposes WorkflowServiceStubs stubs) {
        stubs.shutdown();
    }

    @Produces
    @Singleton
    WorkflowClient workflowClient(WorkflowServiceStubs stubs) {
        return WorkflowClient.newInstance(stubs, WorkflowClientOptions.newBuilder().setNamespace(namespace).build());
    }

    /** Trusts exactly the certificates in {@code caFile}, a PEM bundle. */
    static X509TrustManager trustManager(Path caFile) throws IOException, GeneralSecurityException {
        Collection<? extends Certificate> certificates;
        try (InputStream in = Files.newInputStream(caFile)) {
            certificates = CertificateFactory.getInstance("X.509").generateCertificates(in);
        }
        if (certificates.isEmpty()) {
            throw new GeneralSecurityException(caFile + " holds no certificate");
        }
        KeyStore store = KeyStore.getInstance(KeyStore.getDefaultType());
        store.load(null, null);
        int i = 0;
        for (Certificate c : certificates) {
            store.setCertificateEntry("temporal-ca-" + i++, c);
        }
        TrustManagerFactory factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        factory.init(store);
        for (var tm : factory.getTrustManagers()) {
            if (tm instanceof X509TrustManager x509) {
                return x509;
            }
        }
        throw new GeneralSecurityException("no X.509 trust manager available");
    }
}
{%- endif %}
