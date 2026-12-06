package io.adhar.service.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.temporal.api.enums.v1.IndexedValueType;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowFailedException;
import io.temporal.client.WorkflowOptions;
import io.temporal.client.WorkflowStub;
import io.temporal.client.WorkflowUpdateException;
import io.temporal.common.SearchAttributeKey;
import io.temporal.common.SearchAttributes;
import io.temporal.failure.ApplicationFailure;
import io.temporal.failure.CanceledFailure;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.worker.Worker;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * The saga against Temporal's in-process test server, with TIME SKIPPING: a
 * 72-hour approval timeout and a cooling-off period run in milliseconds, while
 * the workflow code runs exactly as it does on the platform (its timers,
 * retries, Updates and signals are the server's, not mocks).
 */
class OrderFulfilmentWorkflowTest {

    static final String QUEUE = "orders-test";
    static final OrderProperties RULES = new OrderProperties(new BigDecimal("1000"), Duration.ofHours(72), Duration.ofMinutes(5), new BigDecimal("50000"));

    private TestWorkflowEnvironment env;
    private WorkflowClient client;
    private RecordingActivities activities;

    @BeforeEach
    void start() {
        env = TestWorkflowEnvironment.newInstance();
        env.registerSearchAttribute(OrderFulfilmentWorkflowImpl.SUBMITTER_ATTRIBUTE, IndexedValueType.INDEXED_VALUE_TYPE_KEYWORD);
        activities = new RecordingActivities();
        Worker worker = env.newWorker(QUEUE);
        worker.registerWorkflowImplementationTypes(OrderFulfilmentWorkflowImpl.class);
        worker.registerActivitiesImplementations(activities, new OrderPolicyActivitiesImpl(RULES));
        env.start();
        client = env.getWorkflowClient();
    }

    @AfterEach
    void stop() {
        env.close();
    }

    @Test
    void anOrderBelowTheThresholdShipsAfterTheCoolingOffPeriod() {
        OrderFulfilmentWorkflow order = newOrder(null);

        OrderResult result = order.fulfil(order("o-1", "250.00"));

        assertThat(result.status()).isEqualTo(OrderStatus.COMPLETED);
        assertThat(result.trackingId()).isEqualTo("trk-1");
        assertThat(result.decidedBy()).isNull();
        assertThat(activities.calls).containsExactly("reserve", "charge", "ship");
    }

    @Test
    void aLargeOrderWaitsForItsApprovalThenShips() {
        OrderFulfilmentWorkflow order = newOrder("oidc:alice");
        WorkflowClient.start(order::fulfil, order("o-2", "1500.00"));
        awaitStatus(order, OrderStatus.AWAITING_APPROVAL);
        assertThat(activities.calls).containsExactly("reserve");

        OrderStatus next = order.approve(decision("oidc:bob", "approve", "looks fine"));

        assertThat(next).isEqualTo(OrderStatus.CHARGING);
        OrderResult result = WorkflowStub.fromTyped(order).getResult(OrderResult.class);
        assertThat(result.status()).isEqualTo(OrderStatus.COMPLETED);
        assertThat(result.decidedBy()).isEqualTo("oidc:bob");
        assertThat(order.status().approvalRequired()).isTrue();
    }

    @Test
    void aRejectedOrderReleasesItsStock() {
        OrderFulfilmentWorkflow order = newOrder("oidc:alice");
        WorkflowClient.start(order::fulfil, order("o-3", "5000"));
        awaitStatus(order, OrderStatus.AWAITING_APPROVAL);

        assertThat(order.approve(decision("oidc:bob", "reject", "over budget"))).isEqualTo(OrderStatus.REJECTED);

        OrderResult result = WorkflowStub.fromTyped(order).getResult(OrderResult.class);
        assertThat(result.status()).isEqualTo(OrderStatus.REJECTED);
        assertThat(result.reason()).isEqualTo("rejected by oidc:bob: over budget");
        assertThat(activities.calls).containsExactly("reserve", "release:res-1");
    }

    @Test
    void anOrderNobodyApprovesIsRejectedWhenItsTimerFires() {
        OrderFulfilmentWorkflow order = newOrder(null);
        WorkflowClient.start(order::fulfil, order("o-4", "1000"));

        // getResult lets the test server skip the 72 hours.
        OrderResult result = WorkflowStub.fromTyped(order).getResult(OrderResult.class);

        assertThat(result.status()).isEqualTo(OrderStatus.REJECTED);
        assertThat(result.reason()).isEqualTo("not approved within PT72H");
        assertThat(activities.calls).containsExactly("reserve", "release:res-1");
    }

    @Test
    void theSubmitterCannotApproveTheirOwnOrder() {
        OrderFulfilmentWorkflow order = newOrder("oidc:alice");
        WorkflowClient.start(order::fulfil, order("o-5", "2000"));
        awaitStatus(order, OrderStatus.AWAITING_APPROVAL);

        assertThatThrownBy(() -> order.approve(decision("oidc:alice", "approve", null)))
                .isInstanceOf(WorkflowUpdateException.class)
                .rootCause().hasMessageContaining("the person who started this order (oidc:alice) cannot approve it");
        // A refused Update leaves nothing behind: the order is still waiting.
        assertThat(order.status().status()).isEqualTo(OrderStatus.AWAITING_APPROVAL);
        assertThat(order.status().decidedBy()).isNull();
    }

    @Test
    void anApprovalMustNameItsActorAndADecision() {
        OrderFulfilmentWorkflow order = newOrder(null);
        WorkflowClient.start(order::fulfil, order("o-6", "2000"));
        awaitStatus(order, OrderStatus.AWAITING_APPROVAL);

        assertThatThrownBy(() -> order.approve(decision("oidc:bob", "maybe", null)))
                .isInstanceOf(WorkflowUpdateException.class)
                .rootCause().hasMessageContaining("decision is approve or reject, not maybe");
        assertThatThrownBy(() -> order.approve(new ApprovalDecision(null, "approve", null)))
                .isInstanceOf(WorkflowUpdateException.class)
                .rootCause().hasMessageContaining("actor.username");
        order.approve(decision("oidc:bob", "approve", null));
        assertThatThrownBy(() -> order.approve(decision("oidc:carol", "reject", null)))
                .isInstanceOf(WorkflowUpdateException.class)
                .rootCause().hasMessageContaining("not waiting for an approval");
    }

    @Test
    void anOrderBelowTheThresholdNeedsNoApproval() {
        OrderFulfilmentWorkflow order = newOrder(null);
        WorkflowClient.start(order::fulfil, order("o-7", "10"));
        awaitStatus(order, OrderStatus.COOLING_OFF);

        assertThatThrownBy(() -> order.approve(decision("oidc:bob", "approve", null)))
                .isInstanceOf(WorkflowUpdateException.class)
                .rootCause().hasMessageContaining("not waiting for an approval (it is COOLING_OFF)");
    }

    @Test
    void aCancelDuringTheCoolingOffPeriodRefundsAndReleases() {
        OrderFulfilmentWorkflow order = newOrder(null);
        WorkflowClient.start(order::fulfil, order("o-8", "99.50"));
        awaitStatus(order, OrderStatus.COOLING_OFF);

        order.cancel(new CancelRequest("changed my mind"));

        OrderResult result = WorkflowStub.fromTyped(order).getResult(OrderResult.class);
        assertThat(result.status()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(result.reason()).isEqualTo("cancelled: changed my mind");
        // Compensations run in reverse: the refund before the release.
        assertThat(activities.calls).containsExactly("reserve", "charge", "refund:pay-1", "release:res-1");
    }

    @Test
    void aCancelWhileWaitingForApprovalNeedsNoApprover() {
        OrderFulfilmentWorkflow order = newOrder(null);
        WorkflowClient.start(order::fulfil, order("o-9", "3000"));
        awaitStatus(order, OrderStatus.AWAITING_APPROVAL);

        order.cancel(null);

        OrderResult result = WorkflowStub.fromTyped(order).getResult(OrderResult.class);
        assertThat(result.status()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(result.reason()).isEqualTo("cancelled by the customer");
        assertThat(activities.calls).containsExactly("reserve", "release:res-1");
    }

    @Test
    void aDeclinedPaymentFailsTheOrderAndReleasesTheStock() {
        activities.declinePayment = true;
        OrderFulfilmentWorkflow order = newOrder(null);

        assertThatThrownBy(() -> order.fulfil(order("o-10", "20")))
                .isInstanceOf(WorkflowFailedException.class)
                .cause().isInstanceOfSatisfying(ApplicationFailure.class, f -> {
                    assertThat(f.getType()).isEqualTo(OrderFailures.ORDER_FAILED);
                    assertThat(f.getOriginalMessage()).contains("PaymentDeclined: card declined");
                });
        assertThat(activities.calls).containsExactly("reserve", "release:res-1");
        assertThat(order.status().status()).isEqualTo(OrderStatus.FAILED);
    }

    @Test
    void noStockFailsTheOrderWithoutRetrying() {
        activities.outOfStock = true;
        OrderFulfilmentWorkflow order = newOrder(null);

        assertThatThrownBy(() -> order.fulfil(order("o-11", "20"))).isInstanceOf(WorkflowFailedException.class);
        assertThat(activities.reserveAttempts.get()).isEqualTo(1);
        assertThat(activities.calls).isEmpty();
    }

    @Test
    void aTransientFailureIsRetriedUntilTheStepSucceeds() {
        activities.transientReserveFailures = 2;
        OrderFulfilmentWorkflow order = newOrder(null);

        OrderResult result = order.fulfil(order("o-12", "20"));

        assertThat(result.status()).isEqualTo(OrderStatus.COMPLETED);
        assertThat(activities.reserveAttempts.get()).isEqualTo(3);
    }

    @Test
    void anInvalidOrderFailsBeforeAnythingHappens() {
        OrderFulfilmentWorkflow order = newOrder(null);

        assertThatThrownBy(() -> order.fulfil(order("o-13", "0")))
                .isInstanceOf(WorkflowFailedException.class)
                .cause().isInstanceOfSatisfying(ApplicationFailure.class,
                        f -> assertThat(f.getType()).isEqualTo(OrderFailures.INVALID_ORDER));
        assertThatThrownBy(() -> newOrder(null).fulfil(new OrderRequest("o-14", "c", "SKU", 0, BigDecimal.ONE)))
                .isInstanceOf(WorkflowFailedException.class);
        assertThatThrownBy(() -> newOrder(null).fulfil(new OrderRequest("o-15", " ", "SKU", 1, BigDecimal.ONE)))
                .isInstanceOf(WorkflowFailedException.class);
        assertThat(activities.calls).isEmpty();
    }

    @Test
    void cancellingTheRunStillUndoesWhatWasDone() {
        OrderFulfilmentWorkflow order = newOrder(null);
        WorkflowClient.start(order::fulfil, order("o-16", "4000"));
        awaitStatus(order, OrderStatus.AWAITING_APPROVAL);

        WorkflowStub.fromTyped(order).cancel();

        assertThatThrownBy(() -> WorkflowStub.fromTyped(order).getResult(OrderResult.class))
                .isInstanceOf(WorkflowFailedException.class)
                .cause().isInstanceOf(CanceledFailure.class);
        assertThat(activities.calls).containsExactly("reserve", "release:res-1");
    }

    private OrderFulfilmentWorkflow newOrder(String submitter) {
        WorkflowOptions.Builder options = WorkflowOptions.newBuilder()
                .setTaskQueue(QUEUE)
                .setWorkflowId("order-" + UUID.randomUUID());
        if (submitter != null) {
            options.setTypedSearchAttributes(SearchAttributes.newBuilder()
                    .set(SearchAttributeKey.forKeyword(OrderFulfilmentWorkflowImpl.SUBMITTER_ATTRIBUTE), submitter)
                    .build());
        }
        return client.newWorkflowStub(OrderFulfilmentWorkflow.class, options.build());
    }

    static OrderRequest order(String id, String amount) {
        return new OrderRequest(id, "customer-1", "SKU-1", 2, new BigDecimal(amount));
    }

    static ApprovalDecision decision(String who, String decision, String comment) {
        return new ApprovalDecision(new Actor(who, List.of("oidc:ws-team-acme.orders")), decision, comment);
    }

    /** Polls the status query (which, unlike waiting for the result, does not skip time). */
    static void awaitStatus(OrderFulfilmentWorkflow order, OrderStatus wanted) {
        long deadline = System.nanoTime() + Duration.ofSeconds(30).toNanos();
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
                Thread.sleep(20);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
        throw new AssertionError("the order never reached " + wanted + " (last seen: " + seen + ")");
    }
}
