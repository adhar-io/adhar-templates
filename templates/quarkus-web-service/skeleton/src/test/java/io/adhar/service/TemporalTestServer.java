{%- if values.withTemporal %}
package io.adhar.service;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.util.Map;

import io.quarkus.test.common.QuarkusTestResourceLifecycleManager;
import io.temporal.testserver.TestServer;

/**
 * Temporal for the integration tests: the Java SDK's in-process test server,
 * bound to a free local port, which the launched application's client connects
 * to (plaintext, no token, namespace {@code default}) — as a laptop connects to
 * the development server in compose.yaml.
 */
public class TemporalTestServer implements QuarkusTestResourceLifecycleManager {

    private TestServer.PortBoundTestServer server;

    @Override
    public Map<String, String> start() {
        int port;
        try (ServerSocket socket = new ServerSocket(0, 0, InetAddress.getLoopbackAddress())) {
            port = socket.getLocalPort();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        server = TestServer.createPortBoundServer(port);
        return Map.of("adhar.temporal.address", "127.0.0.1:" + port, "adhar.temporal.namespace", "default");
    }

    @Override
    public void stop() {
        if (server != null) {
            server.close();
        }
    }
}
{%- endif %}
