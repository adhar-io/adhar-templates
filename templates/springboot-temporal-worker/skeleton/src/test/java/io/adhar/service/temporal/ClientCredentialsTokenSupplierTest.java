package io.adhar.service.temporal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.http.HttpClient;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The worker's token against a stand-in token endpoint: cached for its life,
 * replaced a minute before its own {@code exp} on the wall clock, the secret
 * re-read on every refresh, and never echoed into an error.
 */
class ClientCredentialsTokenSupplierTest {

    @TempDir
    Path dir;

    private FakeKeycloak keycloak;
    private Path secretFile;
    private final AtomicReference<Instant> now = new AtomicReference<>(Instant.now());
    private final Clock clock = new Clock() {
        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now.get();
        }
    };

    @BeforeEach
    void start() throws Exception {
        keycloak = new FakeKeycloak().client("temporal-w-dev-orders", "s3cret-value", "dev:write");
        secretFile = dir.resolve("clientSecret");
        Files.writeString(secretFile, "s3cret-value\n");
    }

    @AfterEach
    void stop() {
        keycloak.close();
    }

    private ClientCredentialsTokenSupplier supplier(String tokenUrl) {
        return new ClientCredentialsTokenSupplier(
                new PlatformTemporalProperties.Oidc(tokenUrl, "temporal-w-dev-orders", secretFile.toString()),
                HttpClient.newHttpClient(), clock);
    }

    @Test
    void aTokenIsReusedUntilAMinuteBeforeItExpires() {
        ClientCredentialsTokenSupplier tokens = supplier(keycloak.tokenUrl());

        String first = tokens.supply();
        now.set(now.get().plus(Duration.ofSeconds(230)));
        assertThat(tokens.supply()).isSameAs(first);
        assertThat(keycloak.tokensIssued()).isEqualTo(1);

        now.set(now.get().plus(Duration.ofSeconds(20))); // 250 s: inside the last minute of 300
        tokens.supply();
        assertThat(keycloak.tokensIssued()).isEqualTo(2);
    }

    @Test
    void theTokenCarriesTheWorkersPermissionsAndAudience() {
        String token = supplier(keycloak.tokenUrl()).supply();

        String claims = new String(java.util.Base64.getUrlDecoder().decode(token.split("\\.")[1]));
        assertThat(claims).contains("\"aud\":\"temporal\"").contains("\"permissions\":[\"dev:write\"]");
        assertThat(ClientCredentialsTokenSupplier.expiry(token)).isAfter(Instant.now());
    }

    @Test
    void aRotatedSecretIsReadOnTheNextRefresh() throws Exception {
        ClientCredentialsTokenSupplier tokens = supplier(keycloak.tokenUrl());
        tokens.supply();

        keycloak.client("temporal-w-dev-orders", "rotated", "dev:write");
        Files.writeString(secretFile, "rotated");
        now.set(now.get().plus(Duration.ofMinutes(10)));

        assertThat(tokens.supply()).isNotBlank();
        assertThat(keycloak.tokensIssued()).isEqualTo(2);
    }

    @Test
    void aStillValidTokenIsServedWhileKeycloakIsAway() {
        ClientCredentialsTokenSupplier tokens = supplier(keycloak.tokenUrl());
        String token = tokens.supply();
        keycloak.close();

        now.set(now.get().plus(Duration.ofSeconds(250)));
        assertThat(tokens.supply()).isSameAs(token);

        now.set(now.get().plus(Duration.ofMinutes(5)));
        assertThatThrownBy(tokens::supply).isInstanceOf(IllegalStateException.class).hasMessageContaining("cannot be reached");
    }

    @Test
    void aRefusalNamesTheClientAndTheOAuthErrorButNeverTheSecret() throws Exception {
        Files.writeString(secretFile, "wrong-secret");

        assertThatThrownBy(supplier(keycloak.tokenUrl())::supply)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("the token endpoint answered 401 invalid_client for client temporal-w-dev-orders")
                .hasMessageNotContaining("wrong-secret");
    }

    @Test
    void aMissingSecretFileIsNamed() throws Exception {
        Files.delete(secretFile);

        assertThatThrownBy(supplier(keycloak.tokenUrl())::supply)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("cannot read the Temporal client secret");
    }

    @Test
    void anOpaqueTokenLivesForItsExpiresIn() {
        assertThat(ClientCredentialsTokenSupplier.expiry("not-a-jwt")).isNull();
        assertThat(ClientCredentialsTokenSupplier.expiry("a.%%%.c")).isNull();
        assertThat(ClientCredentialsTokenSupplier.expiry("a.e30.c")).isNull(); // {} has no exp
    }
}
