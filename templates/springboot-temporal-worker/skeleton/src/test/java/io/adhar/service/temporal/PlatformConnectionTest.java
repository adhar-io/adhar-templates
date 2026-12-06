package io.adhar.service.temporal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.temporal.serviceclient.WorkflowServiceStubsOptions;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.cert.X509Certificate;
import javax.net.ssl.X509TrustManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** What the platform's connection adds to the client the Temporal starter builds. */
class PlatformConnectionTest {

    @TempDir
    Path dir;

    @Test
    void theTrustManagerTrustsExactlyThePlatformsCa() throws Exception {
        TestPki pki = TestPki.create(dir.resolve("pki"));

        X509TrustManager trust = PlatformConnection.trustManager(pki.caFile());

        assertThat(trust.getAcceptedIssuers()).hasSize(1);
        X509Certificate ca = trust.getAcceptedIssuers()[0];
        assertThat(ca.getSubjectX500Principal().getName()).isEqualTo("CN=adhar-temporal-test-ca");
    }

    @Test
    void aFileWithoutACertificateIsRefused() throws Exception {
        Path empty = Files.writeString(dir.resolve("empty.crt"), "");

        assertThatThrownBy(() -> PlatformConnection.trustManager(empty)).isInstanceOf(GeneralSecurityException.class);
    }

    @Test
    void onThePlatformTheClientGetsTlsAndTheToken() throws Exception {
        TestPki pki = TestPki.create(dir.resolve("pki"));
        PlatformTemporalProperties properties = new PlatformTemporalProperties("orders",
                new PlatformTemporalProperties.Tls(true, TestPki.SERVER_NAME, pki.caFile().toString()),
                new PlatformTemporalProperties.Oidc("http://127.0.0.1:1/token", "c", dir.resolve("s").toString()));
        ClientCredentialsTokenSupplier tokens = new ClientCredentialsTokenSupplier(properties.oidc());

        WorkflowServiceStubsOptions options = new PlatformConnection(properties, tokens)
                .customize(WorkflowServiceStubsOptions.newBuilder().setTarget("127.0.0.1:7233"))
                .build();

        assertThat(options.getSslContext()).isNotNull();
        assertThat(options.getChannelInitializer()).isNotNull();
        assertThat(options.getGrpcMetadataProviders()).hasSize(1);
    }

    @Test
    void onALaptopTheConnectionIsLeftAlone() {
        PlatformTemporalProperties properties = new PlatformTemporalProperties("orders",
                new PlatformTemporalProperties.Tls(false, null, null), new PlatformTemporalProperties.Oidc(null, null, null));

        WorkflowServiceStubsOptions options = new PlatformConnection(properties, null)
                .customize(WorkflowServiceStubsOptions.newBuilder().setTarget("127.0.0.1:7233"))
                .build();

        assertThat(options.getSslContext()).isNull();
        assertThat(options.getGrpcMetadataProviders()).isNullOrEmpty();
    }

    @Test
    void anUnreadableCaFailsWithItsPath() {
        PlatformTemporalProperties properties = new PlatformTemporalProperties("orders",
                new PlatformTemporalProperties.Tls(true, null, dir.resolve("missing.crt").toString()),
                new PlatformTemporalProperties.Oidc(null, null, null));

        assertThatThrownBy(() -> new PlatformConnection(properties, null).customize(WorkflowServiceStubsOptions.newBuilder()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("missing.crt");
    }
}
