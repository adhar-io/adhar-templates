package io.adhar.service.orders;

import io.temporal.workflow.QueryMethod;
import io.temporal.workflow.SignalMethod;
import io.temporal.workflow.UpdateMethod;
import io.temporal.workflow.UpdateValidatorMethod;
import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

/**
 * An order, from reservation to shipment, as one durable workflow: a saga.
 *
 * <p>Every name here is part of a contract with the platform, declared in
 * {@code deploy/base/durableworker.yaml}: the Console's catalogue and the canvas
 * offer the workflow type, the platform only starts types a DurableWorker
 * declares, and it delivers signals and approvals by these names.
 * {@code DurableWorkerContractTest} fails the build when the two disagree.
 */
@WorkflowInterface
public interface OrderFulfilmentWorkflow {

    /** The workflow type: what a DurableRun's {@code spec.workflow.type} names. */
    String TYPE = "OrderFulfilment";
    /** The approval Update (design 0029 §7.6). */
    String APPROVE = "approveOrder";
    /** The cancel signal: a DurableRunAction {@code signal} with this name. */
    String CANCEL = "cancelOrder";
    /** The read-only status query. */
    String STATUS = "status";

    /**
     * Fulfils one order: reserve stock, wait for an approval when the amount
     * needs one, take payment, give the customer a cooling-off period, ship.
     * Anything that fails after a step succeeded undoes that step (compensation).
     *
     * @return how it ended: COMPLETED, REJECTED or CANCELLED
     * @throws io.temporal.failure.ApplicationFailure of type {@link OrderFailures#ORDER_FAILED}
     *         when it could not be fulfilled (after compensating)
     */
    @WorkflowMethod(name = TYPE)
    OrderResult fulfil(OrderRequest order);

    /**
     * Refuses an approval before it is recorded: an Update the validator
     * rejects leaves nothing in the run's history, and the caller is told why.
     */
    @UpdateValidatorMethod(updateName = APPROVE)
    void validateApproval(ApprovalDecision decision);

    /** Approves or rejects an order that is waiting for it; returns the order's status afterwards. */
    @UpdateMethod(name = APPROVE)
    OrderStatus approve(ApprovalDecision decision);

    /** Cancels the order if it has not started shipping; ignored after that. */
    @SignalMethod(name = CANCEL)
    void cancel(CancelRequest request);

    /** Where the order is, at any time, without changing anything. */
    @QueryMethod(name = STATUS)
    OrderSnapshot status();
}
