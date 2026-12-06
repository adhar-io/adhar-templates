package io.adhar.service.temporal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.adhar.service.temporal.PlatformTemporalProperties.Oidc;
import io.adhar.service.temporal.PlatformTemporalProperties.Tls;
import org.junit.jupiter.api.Test;

/** The configurations a worker refuses to start with, each named. */
class PlatformTemporalPropertiesTest {

    private static final Tls TLS = new Tls(true, "temporal-frontend.adhar-system.svc", "/etc/adhar/temporal-ca/ca.crt");
    private static final Oidc OIDC = new Oidc("http://keycloak/token", "temporal-w-dev-orders", "/etc/adhar/temporal-client/clientSecret");
    private static final Oidc NONE = new Oidc(null, null, null);

    @Test
    void thePlatformsConfigurationIsUsable() {
        assertThat(new PlatformTemporalProperties("orders", TLS, OIDC).problems("dev")).isEmpty();
        assertThat(new PlatformTemporalProperties("orders", TLS, OIDC).authenticated()).isTrue();
    }

    @Test
    void aLaptopNeedsNothing() {
        PlatformTemporalProperties local = new PlatformTemporalProperties("orders", new Tls(false, null, null), NONE);

        assertThat(local.problems("default")).isEmpty();
        assertThat(local.authenticated()).isFalse();
    }

    @Test
    void aTokenIsNeverSentWithoutTls() {
        assertThat(new PlatformTemporalProperties("orders", new Tls(false, null, null), OIDC).problems("dev"))
                .singleElement().asString().contains("clear text");
    }

    @Test
    void halfAClientIsRefused() {
        assertThat(new PlatformTemporalProperties("orders", TLS, new Oidc("http://keycloak/token", "", null)).problems("dev"))
                .singleElement().asString().contains("go together");
    }

    @Test
    void tlsNeedsTheCa() {
        assertThat(new PlatformTemporalProperties("orders", new Tls(true, null, " "), NONE).problems("dev"))
                .singleElement().asString().contains("ADHAR_TEMPORAL_CA_FILE");
    }

    @Test
    void theInterpretersNamespaceAndAnEmptyQueueAreRefused() {
        assertThat(new PlatformTemporalProperties(" ", TLS, OIDC).problems("dev.adhar"))
                .hasSize(2)
                .anySatisfy(p -> assertThat(p).contains("platform's interpreter"))
                .anySatisfy(p -> assertThat(p).contains("task-queue"));
    }

    @Test
    void theConfigurationRefusesToBuildAConnectionItMustNotUse() {
        PlatformConnectionConfiguration configuration = new PlatformConnectionConfiguration();

        assertThatThrownBy(() -> configuration.platformConnection(new PlatformTemporalProperties("orders", new Tls(false, null, null), OIDC), "dev"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageStartingWith("Temporal connection refused: ");
        assertThat(configuration.platformConnection(new PlatformTemporalProperties("orders", TLS, OIDC), "dev")).isNotNull();
    }
}
