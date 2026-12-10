package io.adhar.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.adhar.kit.test.temporal.AdharTemporalTest;
import io.adhar.service.orders.OrderFulfilmentWorkflow;
import io.adhar.service.orders.OrderRequest;
import io.adhar.service.orders.OrderResult;
import io.adhar.service.orders.OrderStatus;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * The whole application - the Spring wiring of workflows, activities, rules and
 * the connection - against the Temporal starter's in-process test server: the
 * worker registers on its task queue from the annotations, runs an order end to
 * end through the real activities, and reports itself ready.
 * {@code @AdharTemporalTest} switches the platform's connection settings off,
 * so this passes in a CI pod that carries some of them.
 */
@AdharTemporalTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "management.server.port=0",
        // No collector on the test host: nothing to push to.
        "adhar.tracing.open-telemetry.enabled=false",
        "management.otlp.metrics.export.enabled=false",
})
class WorkerApplicationTest {

    @Autowired
    WorkflowClient client;

    @Value("${adhar.temporal.task-queue}")
    String queue;

    @Value("${local.management.port}")
    int managementPort;

    @Test
    void anOrderRunsThroughTheSpringWiredWorker() {
        OrderFulfilmentWorkflow order = client.newWorkflowStub(OrderFulfilmentWorkflow.class,
                WorkflowOptions.newBuilder().setTaskQueue(queue).setWorkflowId("spring-wired-order").build());

        OrderResult result = order.fulfil(new OrderRequest("o-1", "c-1", "SKU-1", 1, new BigDecimal("12.50")));

        assertThat(result.status()).isEqualTo(OrderStatus.COMPLETED);
        assertThat(result.reservationId()).isEqualTo("res-spring-wired-order");
        assertThat(result.trackingId()).isEqualTo("trk-spring-wired-order");
    }

    @Test
    void theWorkerIsReadyOnceItPolls() throws Exception {
        HttpResponse<String> readiness = get("/health/readiness");

        assertThat(readiness.statusCode()).isEqualTo(200);
        assertThat(readiness.body()).contains("\"status\":\"UP\"");
        assertThat(get("/health/liveness").statusCode()).isEqualTo(200);
        assertThat(get("/metrics").body()).contains("jvm_memory_used_bytes");
    }

    private HttpResponse<String> get(String path) throws Exception {
        return HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + managementPort + path)).build(),
                HttpResponse.BodyHandlers.ofString());
    }
}
