{%- if values.withTemporal %}
package io.adhar.service.temporal;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import io.temporal.authorization.AuthorizationTokenSupplier;

/**
 * The service's bearer token for Temporal: an OAuth 2 client_credentials token
 * from the platform's Keycloak for the service's own client
 * ({@code temporal-w-<namespace>-<name>}, composed by the DurableWorker). Its
 * {@code permissions} claim and audience are what the platform's Temporal
 * authorises every call on.
 *
 * <p>One token is cached and replaced a minute before the {@code exp} it
 * carries. The client secret is re-read from its file on every refresh, so a
 * rotated secret is picked up without a restart. If Keycloak cannot be reached
 * when a refresh is due, a token that has not yet expired is served. Neither the
 * secret nor a response body is ever logged or put in an exception message.
 */
final class ClientCredentialsTokens implements AuthorizationTokenSupplier {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Duration REFRESH_BEFORE_EXPIRY = Duration.ofSeconds(60);

    private final URI tokenUrl;
    private final String clientId;
    private final Path clientSecretFile;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    private String token;
    private Instant expiresAt = Instant.EPOCH;
    private Instant refreshAt = Instant.EPOCH;

    ClientCredentialsTokens(String tokenUrl, String clientId, Path clientSecretFile) {
        this.tokenUrl = URI.create(tokenUrl);
        this.clientId = clientId;
        this.clientSecretFile = clientSecretFile;
    }

    @Override
    public synchronized String supply() {
        Instant now = Instant.now();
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
        HttpResponse<String> response;
        try {
            response = http.send(HttpRequest.newBuilder(tokenUrl)
                            .timeout(Duration.ofSeconds(15))
                            .header("Content-Type", "application/x-www-form-urlencoded")
                            .POST(HttpRequest.BodyPublishers.ofString(form))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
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
            throw new IllegalStateException("the token endpoint answered " + response.statusCode() + " "
                    + body.path("error").asText("") + " for client " + clientId);
        }
        Instant exp = expiry(accessToken);
        if (exp == null) {
            exp = now.plusSeconds(Math.max(body.path("expires_in").asLong(0), 120));
        }
        token = accessToken;
        expiresAt = exp;
        refreshAt = exp.minus(REFRESH_BEFORE_EXPIRY);
    }

    /** The {@code exp} a compact JWT carries (read, not verified: it is the service's own token), or null. */
    static Instant expiry(String jwt) {
        String[] parts = jwt.split("\\.");
        if (parts.length != 3) {
            return null;
        }
        try {
            long exp = JSON.readTree(Base64.getUrlDecoder().decode(parts[1])).path("exp").asLong(0);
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
{%- endif %}
