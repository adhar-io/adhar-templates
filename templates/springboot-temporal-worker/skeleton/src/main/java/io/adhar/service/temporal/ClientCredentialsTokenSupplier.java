package io.adhar.service.temporal;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.temporal.authorization.AuthorizationTokenSupplier;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;

/**
 * The worker's bearer token: an OAuth 2 client_credentials token from the
 * platform's Keycloak for the worker's own client ({@code temporal-w-<ns>-<worker>}).
 * Its {@code permissions} claim ({@code <namespace>:write}) and audience
 * ({@code temporal}) are what the platform's Temporal authorises every call on.
 *
 * <p>Tokens live five minutes (design 0029 D-21). One is cached and replaced a
 * minute before the {@code exp} it carries, compared on the WALL clock: the
 * server checks {@code exp} against its own wall clock, and a cache timed on a
 * monotonic clock keeps serving an expired token after the host was suspended
 * (the platform interpreter's live finding, 2026-12-03). If Keycloak cannot be
 * reached when a refresh is due, a token that has not yet expired is served.
 *
 * <p>The client secret is re-read from its file on every refresh, so a rotated
 * secret is picked up without a restart. Neither the secret nor a response body
 * is ever logged or put in an exception message.
 */
public final class ClientCredentialsTokenSupplier implements AuthorizationTokenSupplier {

    static final Duration REFRESH_BEFORE_EXPIRY = Duration.ofMinutes(1);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final URI tokenUrl;
    private final String clientId;
    private final Path clientSecretFile;
    private final HttpClient http;
    private final Clock clock;

    private String token;
    private Instant expiresAt = Instant.EPOCH;
    private Instant refreshAt = Instant.EPOCH;

    public ClientCredentialsTokenSupplier(PlatformTemporalProperties.Oidc oidc) {
        this(oidc, HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build(), Clock.systemUTC());
    }

    ClientCredentialsTokenSupplier(PlatformTemporalProperties.Oidc oidc, HttpClient http, Clock clock) {
        this.tokenUrl = URI.create(oidc.tokenUrl());
        this.clientId = oidc.clientId();
        this.clientSecretFile = Path.of(oidc.clientSecretFile());
        this.http = http;
        this.clock = clock;
    }

    @Override
    public synchronized String supply() {
        Instant now = clock.instant();
        if (token != null && now.isBefore(refreshAt)) {
            return token;
        }
        try {
            fetch(now);
        } catch (RuntimeException e) {
            if (token != null && now.isBefore(expiresAt)) {
                return token; // Keycloak is briefly away; this one is still valid
            }
            throw e;
        }
        return token;
    }

    private void fetch(Instant now) {
        String secret;
        try {
            secret = Files.readString(clientSecretFile).strip();
        } catch (IOException e) {
            throw new IllegalStateException("cannot read the Temporal client secret at " + clientSecretFile, e);
        }
        String form = "grant_type=client_credentials&client_id=" + encode(clientId) + "&client_secret=" + encode(secret);
        HttpRequest request = HttpRequest.newBuilder(tokenUrl)
                .timeout(Duration.ofSeconds(15))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form))
                .build();
        HttpResponse<String> response;
        try {
            response = http.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new IllegalStateException("the token endpoint " + tokenUrl + " cannot be reached: " + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("interrupted while fetching a Temporal token", e);
        }
        JsonNode body = parse(response.body());
        String accessToken = body.path("access_token").asText("");
        if (response.statusCode() != 200 || accessToken.isEmpty()) {
            // The OAuth error code only: the body may echo what was sent.
            throw new IllegalStateException("the token endpoint answered " + response.statusCode()
                    + " " + body.path("error").asText("") + " for client " + clientId);
        }
        Instant exp = expiry(accessToken);
        if (exp == null) {
            long lifetime = Math.max(body.path("expires_in").asLong(0), 120);
            exp = now.plusSeconds(lifetime);
        }
        token = accessToken;
        expiresAt = exp;
        refreshAt = exp.minus(REFRESH_BEFORE_EXPIRY);
    }

    /** The {@code exp} a JWT carries (read, not verified: it is our own token), or null. */
    static Instant expiry(String jwt) {
        String[] parts = jwt.split("\\.");
        if (parts.length != 3) {
            return null;
        }
        try {
            JsonNode claims = JSON.readTree(Base64.getUrlDecoder().decode(parts[1]));
            long exp = claims.path("exp").asLong(0);
            return exp > 0 ? Instant.ofEpochSecond(exp) : null;
        } catch (IOException | IllegalArgumentException e) {
            return null;
        }
    }

    private static JsonNode parse(String body) {
        try {
            return JSON.readTree(body == null || body.isBlank() ? "{}" : body);
        } catch (IOException e) {
            return JSON.createObjectNode();
        }
    }

    private static String encode(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }
}
