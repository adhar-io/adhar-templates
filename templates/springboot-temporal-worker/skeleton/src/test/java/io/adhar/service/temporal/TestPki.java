package io.adhar.service.temporal;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.Key;
import java.security.KeyStore;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * A throw-away certificate authority and a server certificate for the
 * platform's frontend name, made with the JDK's own keytool when a test runs -
 * never committed, so the repository carries no private key for a secret
 * scanner to find (and none to leak).
 *
 * @param dir        where the files are
 * @param caFile     the CA certificate (PEM): what ADHAR_TEMPORAL_CA_FILE points at
 * @param serverCert the server certificate (PEM), for {@link #SERVER_NAME} only: a test that
 *                   reaches it at localhost must name the server, as the worker does
 *                   with ADHAR_TEMPORAL_TLS_SERVER_NAME
 * @param serverKey  its private key (PKCS #8 PEM)
 */
record TestPki(Path dir, Path caFile, Path serverCert, Path serverKey) {

    /** The name the platform's Temporal frontend certificate carries (ADHAR_TEMPORAL_TLS_SERVER_NAME). */
    static final String SERVER_NAME = "temporal-frontend.adhar-system.svc";
    private static final String PASS = "changeit";

    static TestPki create(Path dir) throws IOException, InterruptedException, GeneralSecurityException {
        Files.createDirectories(dir);
        Path ca = dir.resolve("ca.p12");
        Path server = dir.resolve("server.p12");
        Path csr = dir.resolve("server.csr");
        TestPki pki = new TestPki(dir, dir.resolve("ca.crt"), dir.resolve("frontend.crt"), dir.resolve("frontend.key"));
        keytool("-genkeypair", "-alias", "ca", "-keyalg", "EC", "-groupname", "secp256r1", "-dname", "CN=adhar-temporal-test-ca",
                "-ext", "bc:c", "-validity", "2", "-keystore", ca.toString(), "-storetype", "PKCS12", "-storepass", PASS);
        keytool("-exportcert", "-rfc", "-alias", "ca", "-keystore", ca.toString(), "-storepass", PASS, "-file", pki.caFile().toString());
        keytool("-genkeypair", "-alias", "server", "-keyalg", "EC", "-groupname", "secp256r1", "-dname", "CN=" + SERVER_NAME,
                "-validity", "2", "-keystore", server.toString(), "-storetype", "PKCS12", "-storepass", PASS);
        keytool("-certreq", "-alias", "server", "-keystore", server.toString(), "-storepass", PASS, "-file", csr.toString());
        keytool("-gencert", "-rfc", "-alias", "ca", "-keystore", ca.toString(), "-storepass", PASS, "-infile", csr.toString(),
                "-outfile", pki.serverCert().toString(), "-validity", "2",
                "-ext", "san=dns:" + SERVER_NAME, "-ext", "eku=serverAuth");
        KeyStore store = KeyStore.getInstance("PKCS12");
        try (InputStream in = Files.newInputStream(server)) {
            store.load(in, PASS.toCharArray());
        }
        Key key = store.getKey("server", PASS.toCharArray());
        Files.writeString(pki.serverKey(), pem("PRIVATE KEY", key.getEncoded()));
        for (Path p : List.of(pki.caFile(), pki.serverCert(), pki.serverKey())) {
            p.toFile().setReadable(true, false); // the server container runs as its own user
        }
        return pki;
    }

    private static void keytool(String... args) throws IOException, InterruptedException {
        List<String> command = new ArrayList<>();
        command.add(Path.of(System.getProperty("java.home"), "bin", "keytool").toString());
        command.addAll(List.of(args));
        command.add("-noprompt");
        Process p = new ProcessBuilder(command).redirectErrorStream(true).start();
        String output = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if (!p.waitFor(60, TimeUnit.SECONDS) || p.exitValue() != 0) {
            throw new IOException("keytool " + args[0] + " failed: " + output);
        }
    }

    private static String pem(String type, byte[] der) {
        return "-----BEGIN " + type + "-----\n"
                + Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.US_ASCII)).encodeToString(der)
                + "\n-----END " + type + "-----\n";
    }
}
