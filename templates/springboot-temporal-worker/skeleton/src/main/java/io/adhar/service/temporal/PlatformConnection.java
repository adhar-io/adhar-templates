package io.adhar.service.temporal;

import io.temporal.serviceclient.SimpleSslContextBuilder;
import io.temporal.serviceclient.WorkflowServiceStubsOptions;
import io.temporal.spring.boot.TemporalOptionsCustomizer;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.util.Collection;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Applies the platform's connection to the client the Temporal starter builds:
 * TLS verified against the platform's Temporal CA (and the server name its
 * certificate carries), and the worker's Keycloak token as
 * {@code authorization: Bearer} on every call. On a laptop - nothing configured -
 * it leaves the plaintext connection to the development server alone.
 */
public final class PlatformConnection implements TemporalOptionsCustomizer<WorkflowServiceStubsOptions.Builder> {

    private static final Logger log = LoggerFactory.getLogger(PlatformConnection.class);

    private final PlatformTemporalProperties properties;
    private final ClientCredentialsTokenSupplier tokens;

    public PlatformConnection(PlatformTemporalProperties properties, ClientCredentialsTokenSupplier tokens) {
        this.properties = properties;
        this.tokens = tokens;
    }

    @Override
    public WorkflowServiceStubsOptions.Builder customize(WorkflowServiceStubsOptions.Builder builder) {
        PlatformTemporalProperties.Tls tls = properties.tls();
        if (tls.enabled()) {
            try {
                builder.setSslContext(SimpleSslContextBuilder.noKeyOrCertChain()
                        .setTrustManager(trustManager(Path.of(tls.caFile())))
                        .build());
            } catch (IOException | GeneralSecurityException e) {
                throw new IllegalStateException("cannot build TLS to Temporal from " + tls.caFile() + ": " + e.getMessage(), e);
            }
            if (PlatformTemporalProperties.has(tls.serverName())) {
                builder.setChannelInitializer(channel -> channel.overrideAuthority(tls.serverName()));
            }
        }
        if (tokens != null) {
            builder.addApiKey(tokens);
        }
        if (!tls.enabled() && tokens == null) {
            log.warn("Temporal: plaintext and unauthenticated - local development only (no ADHAR_TEMPORAL_* environment)");
        }
        return builder;
    }

    /** A trust manager that trusts exactly the certificates in {@code caFile} (PEM). */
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
