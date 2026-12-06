package io.adhar.service.temporal;

import java.nio.file.Path;
import java.time.Duration;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.images.builder.Transferable;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;

/**
 * Real Temporal servers for the integration tests, at the server version the
 * platform runs (1.32.2). Public images with explicit tags: CI starts them
 * through kubedock as pods, and reaches them through the host and mapped port
 * Testcontainers reports.
 */
final class TemporalServers {

    /** The Temporal CLI whose development server embeds Temporal Server 1.32.2. */
    static final DockerImageName CLI = DockerImageName.parse("temporalio/temporal:1.10.1");
    /** The server image of the version the platform runs. */
    static final DockerImageName SERVER = DockerImageName.parse("temporalio/server:1.32.2");
    static final int FRONTEND = 7233;

    private TemporalServers() {
    }

    /**
     * The development server: what {@code compose.yaml} runs on a laptop.
     * Plaintext, no authorisation, with the search attribute the platform sets
     * on the runs it starts.
     */
    @SuppressWarnings("resource")
    static GenericContainer<?> devServer() {
        return new GenericContainer<>(CLI)
                .withCommand("server", "start-dev", "--ip", "0.0.0.0", "--headless",
                        "--search-attribute", "AdharSubmitter=Keyword")
                .withExposedPorts(FRONTEND)
                .waitingFor(Wait.forLogMessage(".*Temporal Server:.*", 1).withStartupTimeout(Duration.ofMinutes(2)));
    }

    /**
     * A server configured as the platform's frontend is ({@code temporal/platform-server.yaml}):
     * TLS with {@code pki}'s certificate, and the JWT authorizer trusting
     * {@code jwks}. The JWKS is served from inside the container, so the server
     * needs no route back to the test.
     */
    @SuppressWarnings("resource")
    static GenericContainer<?> platformServer(TestPki pki, String jwks) {
        String serveJwks = "(while true; do { printf 'HTTP/1.0 200 OK\\r\\nContent-Type: application/json\\r\\nConnection: close\\r\\n\\r\\n';"
                + " cat /www/certs; } | nc -l -p 8088 > /dev/null 2>&1; done) &";
        return new GenericContainer<>(SERVER)
                .withCopyToContainer(MountableFile.forClasspathResource("temporal/platform-server.yaml"), "/etc/temporal/adhar.yaml")
                .withCopyToContainer(file(pki.caFile()), "/certs/ca.crt")
                .withCopyToContainer(file(pki.serverCert()), "/certs/frontend.crt")
                .withCopyToContainer(file(pki.serverKey()), "/certs/frontend.key")
                .withCopyToContainer(Transferable.of(jwks), "/www/certs")
                .withEnv("TEMPORAL_SERVER_CONFIG_FILE_PATH", "/etc/temporal/adhar.yaml")
                .withCreateContainerCmdModifier(cmd -> cmd.withEntrypoint("sh"))
                // The services the platform runs, the internal frontend among them: the
                // server's own system workers reach history through it, unauthenticated
                // and fenced (design 0029 INV-T7), instead of through the frontend.
                .withCommand("-c", serveJwks + " exec temporal-server start --service frontend --service internal-frontend"
                        + " --service history --service matching --service worker")
                .withExposedPorts(FRONTEND)
                .waitingFor(Wait.forLogMessage(".*Created gRPC listener.*\"service\":\"frontend\".*", 1)
                        .withStartupTimeout(Duration.ofMinutes(2)));
    }

    static String address(GenericContainer<?> server) {
        return server.getHost() + ":" + server.getMappedPort(FRONTEND);
    }

    private static MountableFile file(Path path) {
        return MountableFile.forHostPath(path, 0644);
    }
}
