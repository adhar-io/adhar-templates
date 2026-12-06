package io.adhar.service.orders;

import io.temporal.activity.ActivityOptions;
import io.temporal.activity.LocalActivityOptions;
import io.temporal.common.RetryOptions;
import io.temporal.common.SearchAttributeKey;
import io.temporal.common.SearchAttributes;
import io.temporal.failure.ActivityFailure;
import io.temporal.failure.ApplicationFailure;
import io.temporal.failure.CanceledFailure;
import io.temporal.spring.boot.WorkflowImpl;
import io.temporal.workflow.Saga;
import io.temporal.workflow.Workflow;
import java.math.BigDecimal;
import java.time.Duration;
import org.slf4j.Logger;

/**
 * The order saga. Workflow code is REPLAYED: after a worker restart Temporal
 * runs it again from the start against the run's recorded history, so it must
 * take the same path every time. That is why it reads time only through
 * {@code Workflow}, configuration only through a recorded local activity, and
 * touches the world only through activities. Change its logic with
 * {@code Workflow.getVersion} so runs in flight keep their path;
 * {@code OrderFulfilmentReplayTest} fails the build when a change would break a
 * recorded run.
 */
@WorkflowImpl(taskQueues = "${adhar.temporal.task-queue}")
public class OrderFulfilmentWorkflowImpl implements OrderFulfilmentWorkflow {

    /**
     * The search attribute the platform sets on every code-first run it starts
     * from a DurableRun: the person (or ServiceAccount) the API server
     * authenticated as its creator. Attested, unlike anything in the input.
     */
    public static final String SUBMITTER_ATTRIBUTE = "AdharSubmitter";

    private static final SearchAttributeKey<String> SUBMITTER = SearchAttributeKey.forKeyword(SUBMITTER_ATTRIBUTE);

    /**
     * The saga's steps: retried with backoff for up to ten attempts (a backend
     * restart, a timeout), never for a business refusal (non-retryable).
     */
    static final ActivityOptions STEP = ActivityOptions.newBuilder()
            .setStartToCloseTimeout(Duration.ofSeconds(30))
            .setRetryOptions(RetryOptions.newBuilder()
                    .setInitialInterval(Duration.ofSeconds(1))
                    .setBackoffCoefficient(2)
                    .setMaximumInterval(Duration.ofMinutes(1))
                    .setMaximumAttempts(10)
                    .setDoNotRetry(OrderFailures.OUT_OF_STOCK, OrderFailures.PAYMENT_DECLINED)
                    .build())
            .build();

    /**
     * Compensations must happen eventually, whatever is down: retried with no
     * attempt limit, for up to a day.
     */
    static final ActivityOptions COMPENSATION = ActivityOptions.newBuilder()
            .setStartToCloseTimeout(Duration.ofSeconds(30))
            .setScheduleToCloseTimeout(Duration.ofDays(1))
            .setRetryOptions(RetryOptions.newBuilder()
                    .setInitialInterval(Duration.ofSeconds(1))
                    .setBackoffCoefficient(2)
                    .setMaximumInterval(Duration.ofMinutes(5))
                    .build())
            .build();

    private final Logger log = Workflow.getLogger(OrderFulfilmentWorkflowImpl.class);
    private final OrderActivities steps = Workflow.newActivityStub(OrderActivities.class, STEP);
    private final OrderActivities compensations = Workflow.newActivityStub(OrderActivities.class, COMPENSATION);
    private final OrderPolicyActivities policy = Workflow.newLocalActivityStub(OrderPolicyActivities.class,
            LocalActivityOptions.newBuilder().setStartToCloseTimeout(Duration.ofSeconds(5)).build());

    private OrderStatus status = OrderStatus.RECEIVED;
    private boolean approvalRequired;
    private ApprovalDecision decision;
    private CancelRequest cancellation;
    private String reason;

    @Override
    public OrderResult fulfil(OrderRequest order) {
        validate(order);
        OrderPolicy rules = policy.currentPolicy();
        Saga saga = new Saga(new Saga.Options.Builder().setContinueWithError(true).build());
        try {
            String reservation = steps.reserveInventory(order);
            saga.addCompensation(compensations::releaseInventory, order, reservation);

            if (order.amount().compareTo(rules.approvalThreshold()) >= 0) {
                approvalRequired = true;
                status = OrderStatus.AWAITING_APPROVAL;
                // A durable timer: it survives worker restarts and deployments, and
                // costs nothing while it waits - hours or months.
                boolean answered = Workflow.await(Duration.ofSeconds(rules.approvalTimeoutSeconds()),
                        () -> decision != null || cancellation != null);
                if (cancellation != null) {
                    return stop(saga, order, OrderStatus.CANCELLED, reservation, null, cancelReason());
                }
                if (!answered) {
                    return stop(saga, order, OrderStatus.REJECTED, reservation, null,
                            "not approved within " + Duration.ofSeconds(rules.approvalTimeoutSeconds()));
                }
                if (!decision.approved()) {
                    return stop(saga, order, OrderStatus.REJECTED, reservation, null, "rejected by " + decidedBy()
                            + (decision.comment() == null || decision.comment().isBlank() ? "" : ": " + decision.comment()));
                }
            } else if (cancellation != null) {
                return stop(saga, order, OrderStatus.CANCELLED, reservation, null, cancelReason());
            }

            status = OrderStatus.CHARGING;
            String payment = steps.chargePayment(order);
            saga.addCompensation(compensations::refundPayment, order, payment);

            status = OrderStatus.COOLING_OFF;
            Workflow.await(Duration.ofSeconds(rules.coolingOffSeconds()), () -> cancellation != null);
            if (cancellation != null) {
                return stop(saga, order, OrderStatus.CANCELLED, reservation, payment, cancelReason());
            }

            status = OrderStatus.SHIPPING;
            String tracking = steps.shipOrder(order, reservation);
            status = OrderStatus.COMPLETED;
            log.info("order {} completed: {}", order.orderId(), tracking);
            return new OrderResult(order.orderId(), status, reservation, payment, tracking, decidedBy(), null);
        } catch (ActivityFailure e) {
            if (e.getCause() instanceof CanceledFailure cancelled) {
                throw runCancelled(saga, cancelled);
            }
            status = OrderStatus.FAILED;
            reason = describe(e);
            compensate(saga);
            throw ApplicationFailure.newNonRetryableFailureWithCause(
                    "order " + order.orderId() + " could not be fulfilled: " + reason, OrderFailures.ORDER_FAILED, e);
        } catch (CanceledFailure e) {
            throw runCancelled(saga, e);
        }
    }

    @Override
    public void validateApproval(ApprovalDecision d) {
        if (d == null || d.actor() == null || d.actor().username() == null || d.actor().username().isBlank()) {
            throw new IllegalArgumentException("an approval names the person deciding (actor.username)");
        }
        if (!ApprovalDecision.APPROVE.equals(d.decision()) && !ApprovalDecision.REJECT.equals(d.decision())) {
            throw new IllegalArgumentException("decision is approve or reject, not " + d.decision());
        }
        if (status != OrderStatus.AWAITING_APPROVAL || decision != null) {
            throw new IllegalStateException("the order is not waiting for an approval (it is " + status + ")");
        }
        String submitter = submitter();
        if (submitter != null && submitter.equals(d.actor().username())) {
            throw new IllegalArgumentException("the person who started this order (" + submitter + ") cannot approve it");
        }
    }

    @Override
    public OrderStatus approve(ApprovalDecision d) {
        decision = d;
        log.info("approval: {} by {}", d.decision(), d.actor().username());
        return d.approved() ? OrderStatus.CHARGING : OrderStatus.REJECTED;
    }

    @Override
    public void cancel(CancelRequest request) {
        if (status == OrderStatus.SHIPPING || isFinished()) {
            log.info("cancel ignored: the order is already {}", status);
            return;
        }
        if (cancellation == null) {
            cancellation = request == null ? new CancelRequest(null) : request;
        }
    }

    @Override
    public OrderSnapshot status() {
        return new OrderSnapshot(status, approvalRequired, decidedBy(), reason);
    }

    private static void validate(OrderRequest o) {
        String problem = null;
        if (o == null) {
            problem = "no order";
        } else if (blank(o.orderId()) || blank(o.customerId()) || blank(o.sku())) {
            problem = "orderId, customerId and sku are required";
        } else if (o.quantity() < 1) {
            problem = "quantity must be at least 1";
        } else if (o.amount() == null || o.amount().compareTo(BigDecimal.ZERO) <= 0) {
            problem = "amount must be positive";
        }
        if (problem != null) {
            throw ApplicationFailure.newNonRetryableFailure("invalid order: " + problem, OrderFailures.INVALID_ORDER);
        }
    }

    private OrderResult stop(Saga saga, OrderRequest order, OrderStatus outcome, String reservation, String payment, String why) {
        status = outcome;
        reason = why;
        compensate(saga);
        log.info("order {} {}: {}", order.orderId(), outcome, why);
        return new OrderResult(order.orderId(), outcome, reservation, payment, null, decidedBy(), why);
    }

    /** The RUN itself was cancelled (not the order): undo what was done, then let the cancellation stand. */
    private CanceledFailure runCancelled(Saga saga, CanceledFailure e) {
        status = OrderStatus.CANCELLED;
        reason = "the run was cancelled";
        compensate(saga);
        return e;
    }

    /** Compensates in a scope a cancellation of the run cannot interrupt. */
    private static void compensate(Saga saga) {
        Workflow.newDetachedCancellationScope(saga::compensate).run();
    }

    private String submitter() {
        SearchAttributes attributes = Workflow.getTypedSearchAttributes();
        return attributes.containsKey(SUBMITTER) ? attributes.get(SUBMITTER) : null;
    }

    private String decidedBy() {
        return decision == null ? null : decision.actor().username();
    }

    private String cancelReason() {
        return cancellation.reason() == null || cancellation.reason().isBlank()
                ? "cancelled by the customer" : "cancelled: " + cancellation.reason();
    }

    private boolean isFinished() {
        return status == OrderStatus.COMPLETED || status == OrderStatus.REJECTED
                || status == OrderStatus.CANCELLED || status == OrderStatus.FAILED;
    }

    private static String describe(ActivityFailure e) {
        Throwable cause = e.getCause();
        if (cause instanceof ApplicationFailure af) {
            return af.getType() + ": " + af.getOriginalMessage();
        }
        return cause == null ? e.getMessage() : cause.getMessage();
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }
}
