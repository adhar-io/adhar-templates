package io.adhar.service.temporal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.adhar.kit.temporal.auth.AdharTemporalAuthPlugin;
import com.adhar.kit.temporal.auth.ClientCredentialsSupplier;
import com.adhar.kit.temporal.config.AdharTemporalProperties;
import io.adhar.service.orders.OrderFulfilmentWorkflow;
import io.adhar.service.orders.OrderRequest;
import io.adhar.service.orders.OrderResult;
import io.adhar.service.orders.OrderStatus;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.temporal.api.common.v1.WorkflowType;
import io.temporal.api.enums.v1.IndexedValueType;
import io.temporal.api.operatorservice.v1.AddSearchAttributesRequest;
import io.temporal.api.taskqueue.v1.TaskQueue;
import io.temporal.api.workflowservice.v1.DescribeNamespaceRequest;
import io.temporal.api.workflowservice.v1.RegisterNamespaceRequest;
import io.temporal.api.workflowservice.v1.StartWorkflowExecutionRequest;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import io.temporal.client.WorkflowStub;
import io.temporal.common.SearchAttributeKey;
import io.temporal.serviceclient.OperatorServiceStubs;
import io.temporal.serviceclient.OperatorServiceStubsOptions;
import io.temporal.serviceclient.SimpleSslContextBuilder;
import io.temporal.serviceclient.WorkflowServiceStubs;
import io.temporal.serviceclient.WorkflowServiceStubsOptions;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;

/**
 * The worker the way the PLATFORM runs it (design 0029 §4.4, §6.5): TLS to a
 * frontend whose certificate only the platform's CA signs, a client_credentials
 * token from the worker's own Keycloak client on every call, and a Temporal
 * server that authorises each call on the token's {@code permissions} claim and
 * audience - configured as the platform's is. The worker is given exactly what
 * the DurableWorker composes: {@code <namespace>:write} and nothing else.
 *
 * <p>So the build proves, before the image reaches a cluster: the worker runs
 * workflows with that grant alone; it cannot reach the interpreter's namespace;
 * a person's read-only token cannot start a run; nothing without a token gets
 * in; and a server the platform's CA did not sign is refused.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "management.server.port=0",
        "app.orders.cooling-off=1s",
        "adhar.tracing.open-telemetry.enabled=false",
        "management.otlp.metrics.export.enabled=false",
})
class PlatformAuthIT {

    /** The environment's Kubernetes namespace, and so its Temporal namespace. */
    static final String NAMESPACE = "shop-dev";
    /** What the platform's keycloak reconciler names a worker's client: temporal-w-<namespace>-<worker>. */
    static final String CLIENT = "temporal-w-shop-dev-orders";

    private static final Platform PLATFORM = Platform.start();

    @DynamicPropertySource
    static void platform(DynamicPropertyRegistry registry) {
        // Exactly the ADHAR_TEMPORAL_* environment ConfigMap <name>-temporal carries.
        registry.add("spring.temporal.connection.target", PLATFORM::address);
        registry.add("spring.temporal.namespace", () -> NAMESPACE);
        registry.add("adhar.temporal.tls.enabled", () -> "true");
        registry.add("adhar.temporal.tls.server-name", () -> TestPki.SERVER_NAME);
        registry.add("adhar.temporal.tls.ca-file", () -> PLATFORM.pki().caFile().toString());
        registry.add("adhar.temporal.oidc.token-url", () -> PLATFORM.keycloak().tokenUrl());
        registry.add("adhar.temporal.oidc.client-id", () -> CLIENT);
        registry.add("adhar.temporal.oidc.client-secret-file", () -> PLATFORM.secretFile().toString());
    }

    @AfterAll
    static void stop() {
        PLATFORM.server().stop();
        PLATFORM.keycloak().close();
    }

    @Autowired
    WorkflowClient client;

    @Value("${adhar.temporal.task-queue}")
    String queue;

    @Value("${local.management.port}")
    int managementPort;

    @Value("${spring.application.name}")
    String application;

    @Test
    void theWorkerRunsWorkflowsWithItsOwnTokenOverTls() {
        OrderFulfilmentWorkflow order = client.newWorkflowStub(OrderFulfilmentWorkflow.class,
                WorkflowOptions.newBuilder().setTaskQueue(queue).setWorkflowId("order-" + UUID.randomUUID()).build());

        OrderResult result = order.fulfil(new OrderRequest("o-1", "c-1", "SKU-1", 1, new BigDecimal("42")));

        assertThat(result.status()).isEqualTo(OrderStatus.COMPLETED);
        assertThat(PLATFORM.keycloak().tokensIssued()).isPositive();
        // adhar-kit-temporal stamps the search attributes the TemporalNamespace
        // registers, so the Console can find this application's runs.
        assertThat(WorkflowStub.fromTyped(order).describe().getTypedSearchAttributes()
                .get(SearchAttributeKey.forKeyword("AdharApplication"))).isEqualTo(application);
    }

    @Test
    void theWorkerIsReadyOverTls() throws Exception {
        HttpResponse<String> readiness = HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + managementPort + "/health/readiness")).build(),
                HttpResponse.BodyHandlers.ofString());

        assertThat(readiness.statusCode()).isEqualTo(200);
        assertThat(readiness.body()).contains("\"status\":\"UP\"");
    }

    @Test
    void theWorkersTokenDoesNotReachTheInterpretersNamespace() {
        String workerToken = new ClientCredentialsSupplier(oidc()).supply();
        WorkflowServiceStubs stubs = PLATFORM.stubs(workerToken);
        try {
            assertThat(stubs.blockingStub().describeNamespace(describe(NAMESPACE)).getNamespaceInfo().getName()).isEqualTo(NAMESPACE);
            assertDenied(() -> stubs.blockingStub().describeNamespace(describe(NAMESPACE + ".adhar")));
        } finally {
            stubs.shutdownNow();
        }
    }

    @Test
    void aPersonsReadOnlyTokenCannotStartARun() {
        WorkflowServiceStubs stubs = PLATFORM.stubs(PLATFORM.keycloak().mint("oidc:jane", NAMESPACE + ":read", NAMESPACE + ".adhar:read"));
        try {
            assertThat(stubs.blockingStub().describeNamespace(describe(NAMESPACE)).getNamespaceInfo().getName()).isEqualTo(NAMESPACE);
            assertDenied(() -> stubs.blockingStub().startWorkflowExecution(StartWorkflowExecutionRequest.newBuilder()
                    .setNamespace(NAMESPACE)
                    .setWorkflowId("forged-" + UUID.randomUUID())
                    .setRequestId(UUID.randomUUID().toString())
                    .setWorkflowType(WorkflowType.newBuilder().setName(OrderFulfilmentWorkflow.TYPE))
                    .setTaskQueue(TaskQueue.newBuilder().setName(queue))
                    .build()));
        } finally {
            stubs.shutdownNow();
        }
    }

    @Test
    void aCallWithoutATokenIsRefused() {
        WorkflowServiceStubs stubs = PLATFORM.stubs(null);
        try {
            assertDenied(() -> stubs.blockingStub().describeNamespace(describe(NAMESPACE)));
        } finally {
            stubs.shutdownNow();
        }
    }

    @Test
    void theWorkersConnectionRefusesAServerThePlatformsCaDidNotSign() throws Exception {
        // The worker's own connection code, trusting a CA that did not sign this
        // server: the handshake must fail before any token is sent.
        TestPki stranger = TestPki.create(PLATFORM.dir().resolve("stranger"));
        AdharTemporalProperties.Tls tls = new AdharTemporalProperties.Tls();
        tls.setEnabled(true);
        tls.setServerName(TestPki.SERVER_NAME);
        tls.setCaFile(stranger.caFile().toString());
        WorkflowServiceStubsOptions.Builder options = WorkflowServiceStubsOptions.newBuilder().setTarget(PLATFORM.address());
        new AdharTemporalAuthPlugin(tls, new ClientCredentialsSupplier(oidc())).configureServiceStubs(options);
        WorkflowServiceStubs stubs = WorkflowServiceStubs.newServiceStubs(options.build());
        try {
            assertThatThrownBy(() -> stubs.blockingStub().describeNamespace(describe(NAMESPACE)))
                    .isInstanceOfSatisfying(StatusRuntimeException.class,
                            e -> assertThat(e.getStatus().getCode()).isEqualTo(Status.Code.UNAVAILABLE));
        } finally {
            stubs.shutdownNow();
        }
    }

    /** The worker's Keycloak client, as ADHAR_TEMPORAL_OIDC_* configure it. */
    private static AdharTemporalProperties.Oidc oidc() {
        AdharTemporalProperties.Oidc oidc = new AdharTemporalProperties.Oidc();
        oidc.setTokenUrl(PLATFORM.keycloak().tokenUrl());
        oidc.setClientId(CLIENT);
        oidc.setClientSecretFile(PLATFORM.secretFile().toString());
        return oidc;
    }

    private static DescribeNamespaceRequest describe(String namespace) {
        return DescribeNamespaceRequest.newBuilder().setNamespace(namespace).build();
    }

    private static void assertDenied(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOfSatisfying(StatusRuntimeException.class,
                e -> assertThat(e.getStatus().getCode()).isIn(Status.Code.PERMISSION_DENIED, Status.Code.UNAUTHENTICATED));
    }

    /**
     * The platform in miniature: a CA, a Keycloak issuing the worker's client its
     * token, and a Temporal server trusting that Keycloak, with the namespace pair
     * a Project's TemporalNamespace provisions ({@code <ns>} and {@code <ns>.adhar})
     * and its search attributes: the one the platform sets on the runs it starts,
     * and the two adhar-kit-temporal stamps on every run a service starts.
     */
    record Platform(Path dir, TestPki pki, FakeKeycloak keycloak, GenericContainer<?> server, Path secretFile) {

        static Platform start() {
            try {
                Path dir = Files.createTempDirectory("temporal-platform");
                TestPki pki = TestPki.create(dir.resolve("pki"));
                Path secret = Files.writeString(dir.resolve("clientSecret"), UUID.randomUUID() + "\n");
                FakeKeycloak keycloak = new FakeKeycloak()
                        // What the platform grants a DurableWorker: <ns>:write, nothing else.
                        .client(CLIENT, Files.readString(secret).strip(), NAMESPACE + ":write");
                GenericContainer<?> server = TemporalServers.platformServer(pki, keycloak.jwks());
                server.start();
                Platform platform = new Platform(dir, pki, keycloak, server, secret);
                platform.provision();
                return platform;
            } catch (Exception e) {
                throw new IllegalStateException("could not start the platform's Temporal", e);
            }
        }

        String address() {
            return TemporalServers.address(server);
        }

        WorkflowServiceStubs stubs(String token) {
            return stubs(token, pki.caFile());
        }

        WorkflowServiceStubs stubs(String token, Path ca) {
            WorkflowServiceStubsOptions.Builder options = WorkflowServiceStubsOptions.newBuilder().setTarget(address());
            secure(options, ca);
            if (token != null) {
                options.addApiKey(() -> token);
            }
            return WorkflowServiceStubs.newServiceStubs(options.build());
        }

        /** What the TemporalNamespace provisioner does with the platform's admin client. */
        private void provision() throws Exception {
            String admin = keycloak.mint("temporal-provisioner", "temporal-system:admin");
            WorkflowServiceStubs stubs = stubs(admin);
            OperatorServiceStubsOptions.Builder operatorOptions = OperatorServiceStubsOptions.newBuilder().setTarget(address());
            secure(operatorOptions, pki.caFile());
            operatorOptions.addApiKey(() -> admin);
            OperatorServiceStubs operator = OperatorServiceStubs.newServiceStubs(operatorOptions.validateAndBuildWithDefaults());
            try {
                long deadline = System.nanoTime() + Duration.ofSeconds(90).toNanos();
                for (String ns : new String[] {NAMESPACE, NAMESPACE + ".adhar"}) {
                    while (true) {
                        try {
                            stubs.blockingStub().registerNamespace(RegisterNamespaceRequest.newBuilder().setNamespace(ns)
                                    .setWorkflowExecutionRetentionPeriod(com.google.protobuf.Duration.newBuilder().setSeconds(86_400)).build());
                            break;
                        } catch (StatusRuntimeException e) {
                            if (e.getStatus().getCode() == Status.Code.ALREADY_EXISTS) {
                                break;
                            }
                            if (System.nanoTime() > deadline) {
                                throw e;
                            }
                            Thread.sleep(500); // the server is still coming up
                        }
                    }
                }
                operator.blockingStub().addSearchAttributes(AddSearchAttributesRequest.newBuilder().setNamespace(NAMESPACE)
                        .putSearchAttributes("AdharSubmitter", IndexedValueType.INDEXED_VALUE_TYPE_KEYWORD)
                        .putSearchAttributes("AdharApplication", IndexedValueType.INDEXED_VALUE_TYPE_KEYWORD)
                        .putSearchAttributes("AdharEnvironment", IndexedValueType.INDEXED_VALUE_TYPE_KEYWORD).build());
            } finally {
                operator.shutdownNow();
                stubs.shutdownNow();
            }
        }

        private static void secure(io.temporal.serviceclient.ServiceStubsOptions.Builder<?> options, Path ca) {
            try {
                options.setSslContext(SimpleSslContextBuilder.noKeyOrCertChain().setTrustManager(AdharTemporalAuthPlugin.trustManager(ca)).build());
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
            options.setChannelInitializer(channel -> channel.overrideAuthority(TestPki.SERVER_NAME));
        }
    }
}
