package io.adhar.service.temporal;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.math.BigInteger;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * The part of the platform's Keycloak a Temporal worker talks to: a
 * client_credentials token endpoint, minting RS256 JWTs in the shape the
 * realm's {@code temporal} client scope gives them - audience {@code temporal}
 * and the client's roles in the {@code permissions} claim - and the signing key
 * as a JWKS document for the Temporal server.
 */
final class FakeKeycloak implements AutoCloseable {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final KeyPair keys;
    private final HttpServer server;
    private final Map<String, Client> clients = new ConcurrentHashMap<>();
    private final AtomicInteger tokensIssued = new AtomicInteger();
    private volatile long lifetimeSeconds = 300;
    private volatile boolean closed;

    private record Client(String secret, List<String> permissions) {
    }

    FakeKeycloak() throws IOException, GeneralSecurityException {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        keys = generator.generateKeyPair();
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/token", this::token);
        server.start();
    }

    /** Registers a confidential client and the Temporal permissions its token carries. */
    FakeKeycloak client(String id, String secret, String... permissions) {
        clients.put(id, new Client(secret, List.of(permissions)));
        return this;
    }

    void lifetimeSeconds(long seconds) {
        lifetimeSeconds = seconds;
    }

    String tokenUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/token";
    }

    int tokensIssued() {
        return tokensIssued.get();
    }

    /** A token for {@code permissions}, as an administrator's or another client's would be. */
    String mint(String subject, String... permissions) {
        Instant now = Instant.now();
        Map<String, Object> claims = new LinkedHashMap<>();
        claims.put("iss", "http://keycloak.adhar-system.svc.cluster.local:8080/realms/adhar");
        claims.put("sub", subject);
        claims.put("azp", subject);
        claims.put("aud", "temporal");
        claims.put("iat", now.getEpochSecond());
        claims.put("exp", now.plusSeconds(lifetimeSeconds).getEpochSecond());
        claims.put("permissions", Arrays.asList(permissions));
        try {
            String header = b64(JSON.writeValueAsBytes(Map.of("alg", "RS256", "typ", "JWT", "kid", "test")));
            String body = b64(JSON.writeValueAsBytes(claims));
            Signature rsa = Signature.getInstance("SHA256withRSA");
            rsa.initSign(keys.getPrivate());
            rsa.update((header + "." + body).getBytes(StandardCharsets.US_ASCII));
            return header + "." + body + "." + b64(rsa.sign());
        } catch (IOException | GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The realm's signing key, as the JWKS document the Temporal server fetches. */
    String jwks() throws IOException {
        RSAPublicKey pub = (RSAPublicKey) keys.getPublic();
        Map<String, Object> key = Map.of("kty", "RSA", "kid", "test", "use", "sig", "alg", "RS256",
                "n", b64(unsigned(pub.getModulus())), "e", b64(unsigned(pub.getPublicExponent())));
        return JSON.writeValueAsString(Map.of("keys", List.of(key)));
    }

    private void token(HttpExchange exchange) throws IOException {
        Map<String, String> form = new HashMap<>();
        for (String pair : new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8).split("&")) {
            String[] kv = pair.split("=", 2);
            form.put(URLDecoder.decode(kv[0], StandardCharsets.UTF_8), kv.length > 1 ? URLDecoder.decode(kv[1], StandardCharsets.UTF_8) : "");
        }
        Client client = clients.get(form.get("client_id"));
        if (!"client_credentials".equals(form.get("grant_type")) || client == null || !client.secret().equals(form.get("client_secret"))) {
            respond(exchange, 401, Map.of("error", "invalid_client", "error_description", "Invalid client or Invalid client credentials"));
            return;
        }
        tokensIssued.incrementAndGet();
        respond(exchange, 200, Map.of("access_token", mint(form.get("client_id"), client.permissions().toArray(String[]::new)),
                "expires_in", lifetimeSeconds, "token_type", "Bearer"));
    }

    private static void respond(HttpExchange exchange, int status, Map<String, Object> body) throws IOException {
        byte[] bytes = JSON.writeValueAsBytes(body);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (var out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    private static byte[] unsigned(BigInteger i) {
        byte[] b = i.toByteArray();
        return b[0] == 0 ? Arrays.copyOfRange(b, 1, b.length) : b;
    }

    private static String b64(byte[] b) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }

    @Override
    public synchronized void close() {
        if (!closed) {
            closed = true;
            server.stop(0);
        }
    }
}
