package io.adhar.service.orders;

import static org.assertj.core.api.Assertions.assertThat;

import io.temporal.api.enums.v1.IndexedValueType;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowClientOptions;
import io.temporal.client.WorkflowOptions;
import io.temporal.client.WorkflowStub;
import io.temporal.common.SearchAttributeKey;
import io.temporal.common.SearchAttributes;
import io.temporal.testing.TestEnvironmentOptions;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.testing.WorkflowReplayer;
import io.temporal.worker.Worker;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/**
 * Replays RECORDED runs against the current workflow code. A run in flight when
 * a new version deploys is replayed by the new code, and must take the same
 * path; if it would not, its next workflow task fails with a non-determinism
 * error in production. This test makes that a build failure instead.
 *
 * <p>When a change is deliberate, guard it with {@code Workflow.getVersion} so
 * old runs keep their path - and this test passes again. When the histories
 * describe behaviour you have removed for good (no such run can be in flight
 * any more), record them again:
 * {@code mvn test -Dtest=OrderFulfilmentReplayTest -Dhistories.record=true}.
 */
class OrderFulfilmentReplayTest {

    static final List<String> HISTORIES = List.of("approved-order", "cancelled-during-cooling-off");

    @Test
    void everyRecordedRunReplaysOnTheCurrentCode() throws Exception {
        for (String name : HISTORIES) {
            WorkflowReplayer.replayWorkflowExecutionFromResource("histories/" + name + ".json", OrderFulfilmentWorkflowImpl.class);
        }
    }

    /** Records the histories above from the current code (run on purpose, never in CI). */
    @Test
    @EnabledIfSystemProperty(named = "histories.record", matches = "true")
    void record() throws Exception {
        TestWorkflowEnvironment env = TestWorkflowEnvironment.newInstance(TestEnvironmentOptions.newBuilder()
                // A fixed identity: the default names the recording machine.
                .setWorkflowClientOptions(WorkflowClientOptions.newBuilder().setIdentity("adhar-replay-recorder").build())
                .build());
        try {
            env.registerSearchAttribute(OrderFulfilmentWorkflowImpl.SUBMITTER_ATTRIBUTE, IndexedValueType.INDEXED_VALUE_TYPE_KEYWORD);
            Worker worker = env.newWorker("orders");
            worker.registerWorkflowImplementationTypes(OrderFulfilmentWorkflowImpl.class);
            worker.registerActivitiesImplementations(new RecordingActivities(), new OrderPolicyActivitiesImpl(OrderFulfilmentWorkflowTest.RULES));
            env.start();
            WorkflowClient client = env.getWorkflowClient();

            OrderFulfilmentWorkflow approved = start(client, "approved-order", "oidc:alice");
            WorkflowClient.start(approved::fulfil, new OrderRequest("o-1", "c-1", "SKU-1", 2, new BigDecimal("1500")));
            OrderFulfilmentWorkflowTest.awaitStatus(approved, OrderStatus.AWAITING_APPROVAL);
            approved.approve(OrderFulfilmentWorkflowTest.decision("oidc:bob", "approve", "ok"));
            WorkflowStub.fromTyped(approved).getResult(OrderResult.class);
            write(client, "approved-order");

            OrderFulfilmentWorkflow cancelled = start(client, "cancelled-during-cooling-off", null);
            WorkflowClient.start(cancelled::fulfil, new OrderRequest("o-2", "c-1", "SKU-1", 1, new BigDecimal("20")));
            OrderFulfilmentWorkflowTest.awaitStatus(cancelled, OrderStatus.COOLING_OFF);
            cancelled.cancel(new CancelRequest("changed my mind"));
            assertThat(WorkflowStub.fromTyped(cancelled).getResult(OrderResult.class).status()).isEqualTo(OrderStatus.CANCELLED);
            write(client, "cancelled-during-cooling-off");
        } finally {
            env.close();
        }
    }

    private static OrderFulfilmentWorkflow start(WorkflowClient client, String id, String submitter) {
        WorkflowOptions.Builder options = WorkflowOptions.newBuilder().setTaskQueue("orders").setWorkflowId(id)
                .setWorkflowExecutionTimeout(Duration.ofDays(7));
        if (submitter != null) {
            options.setTypedSearchAttributes(SearchAttributes.newBuilder()
                    .set(SearchAttributeKey.forKeyword(OrderFulfilmentWorkflowImpl.SUBMITTER_ATTRIBUTE), submitter).build());
        }
        return client.newWorkflowStub(OrderFulfilmentWorkflow.class, options.build());
    }

    private static void write(WorkflowClient client, String id) throws Exception {
        Path out = Path.of("src/test/resources/histories", id + ".json");
        Files.createDirectories(out.getParent());
        Files.writeString(out, client.fetchHistory(id).toJson(true) + "\n");
    }
}
