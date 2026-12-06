package io.adhar.service.temporal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.adhar.service.orders.Actor;
import io.adhar.service.orders.ApprovalDecision;
import io.adhar.service.orders.OrderFulfilmentWorkflow;
import io.adhar.service.orders.OrderFulfilmentWorkflowImpl;
import io.adhar.service.orders.OrderRequest;
import io.adhar.service.orders.OrderResult;
import io.adhar.service.orders.OrderStatus;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowFailedException;
import io.temporal.client.WorkflowOptions;
import io.temporal.client.WorkflowStub;
import io.temporal.client.WorkflowUpdateException;
import io.temporal.common.SearchAttributeKey;
import io.temporal.common.SearchAttributes;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * The worker against a REAL Temporal server: the development server
 * {@code compose.yaml} runs on a laptop, embedding the server version the
 * platform runs. Real timers, Updates, signals, retries and compensation over
 * gRPC - and the metrics the alerts in deploy/base/alerts.yaml read.
 */
@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "management.server.port=0",
        "app.orders.cooling-off=1s",
        "app.orders.approval-timeout=2m",
        "adhar.tracing.open-telemetry.enabled=false",
        "management.otlp.metrics.export.enabled=false",
})
class DevServerIT {

    @Container
    static final GenericContainer<?> TEMPORAL = TemporalServers.devServer();

    @DynamicPropertySource
    static void temporal(DynamicPropertyRegistry registry) {
        registry.add("spring.temporal.connection.target", () -> TemporalServers.address(TEMPORAL));
        registry.add("spring.temporal.namespace", () -> "default");
    }

    @Autowired
    WorkflowClient client;

    @Value("${adhar.temporal.task-queue}")
    String queue;

    @Value("${local.management.port}")
    int managementPort;

    @Test
    void aSmallOrderShips() {
        OrderResult result = order(null).fulfil(new OrderRequest("o-1", "c-1", "SKU-1", 1, new BigDecimal("12.50")));

        assertThat(result.status()).isEqualTo(OrderStatus.COMPLETED);
        assertThat(result.trackingId()).startsWith("trk-");
    }

    @Test
    void aLargeOrderIsApprovedBySomeoneOtherThanItsSubmitter() {
        OrderFulfilmentWorkflow order = order("oidc:alice");
        WorkflowClient.start(order::fulfil, new OrderRequest("o-2", "c-1", "SKU-1", 3, new BigDecimal("2500")));
        awaitStatus(order, OrderStatus.AWAITING_APPROVAL);

        assertThatThrownBy(() -> order.approve(decision("oidc:alice")))
                .isInstanceOf(WorkflowUpdateException.class)
                .rootCause().hasMessageContaining("cannot approve it");
        assertThat(order.approve(decision("oidc:bob"))).isEqualTo(OrderStatus.CHARGING);

        OrderResult result = WorkflowStub.fromTyped(order).getResult(OrderResult.class);
        assertThat(result.status()).isEqualTo(OrderStatus.COMPLETED);
        assertThat(result.decidedBy()).isEqualTo("oidc:bob");
    }

    @Test
    void aDeclinedOrderFailsAndTheAlertsSeriesArePublished() throws Exception {
        OrderFulfilmentWorkflow order = order(null);
        WorkflowClient.start(order::fulfil, new OrderRequest("o-3", "c-1", "SKU-1", 1, new BigDecimal("60000")));
        awaitStatus(order, OrderStatus.AWAITING_APPROVAL);
        order.approve(decision("oidc:bob"));

        assertThatThrownBy(() -> WorkflowStub.fromTyped(order).getResult(OrderResult.class)).isInstanceOf(WorkflowFailedException.class);
        assertThat(order.status().status()).isEqualTo(OrderStatus.FAILED);

        // Every temporal_* series deploy/base/alerts.yaml selects, and the one the
        // platform's delivery verification reads (design 0029 §10.4). The SDK
        // reports to Micrometer every ten seconds, so a counter appears on the
        // scrape after the next report.
        List<String> wanted = new java.util.ArrayList<>(alertSeries());
        wanted.add("temporal_worker_task_slots_available");
        wanted.add("temporal_workflow_completed_total");
        long deadline = System.nanoTime() + Duration.ofSeconds(45).toNanos();
        List<String> missing = wanted;
        while (!missing.isEmpty() && System.nanoTime() < deadline) {
            Thread.sleep(1000);
            String metrics = get("/metrics").body();
            missing = wanted.stream().filter(s -> !Pattern.compile("(?m)^" + s + "\\{").matcher(metrics).find()).toList();
        }
        assertThat(missing).as("series the alerts read but /metrics does not publish").isEmpty();
    }

    @Test
    void theWorkerIsReady() throws Exception {
        HttpResponse<String> readiness = get("/health/readiness");

        assertThat(readiness.statusCode()).isEqualTo(200);
        assertThat(readiness.body()).contains("\"status\":\"UP\"");
    }

    /** The temporal_* series named in deploy/base/alerts.yaml. */
    static List<String> alertSeries() throws Exception {
        Matcher m = Pattern.compile("temporal_[a-z_]+").matcher(Files.readString(Path.of("deploy/base/alerts.yaml")));
        List<String> out = m.results().map(r -> r.group()).distinct().toList();
        assertThat(out).isNotEmpty();
        return out;
    }

    private OrderFulfilmentWorkflow order(String submitter) {
        WorkflowOptions.Builder options = WorkflowOptions.newBuilder().setTaskQueue(queue).setWorkflowId("order-" + UUID.randomUUID());
        if (submitter != null) {
            options.setTypedSearchAttributes(SearchAttributes.newBuilder()
                    .set(SearchAttributeKey.forKeyword(OrderFulfilmentWorkflowImpl.SUBMITTER_ATTRIBUTE), submitter).build());
        }
        return client.newWorkflowStub(OrderFulfilmentWorkflow.class, options.build());
    }

    static ApprovalDecision decision(String who) {
        return new ApprovalDecision(new Actor(who, List.of("oidc:ws-team-acme.orders")), ApprovalDecision.APPROVE, null);
    }

    static void awaitStatus(OrderFulfilmentWorkflow order, OrderStatus wanted) {
        long deadline = System.nanoTime() + Duration.ofSeconds(60).toNanos();
        OrderStatus seen = null;
        while (System.nanoTime() < deadline) {
            try {
                seen = order.status().status();
                if (seen == wanted) {
                    return;
                }
            } catch (RuntimeException notStartedYet) {
                // the first workflow task has not run yet
            }
            try {
                Thread.sleep(100);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
        throw new AssertionError("the order never reached " + wanted + " (last seen: " + seen + ")");
    }

    private HttpResponse<String> get(String path) throws Exception {
        return HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + managementPort + path)).build(),
                HttpResponse.BodyHandlers.ofString());
    }
}
