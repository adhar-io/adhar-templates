package io.adhar.service.orders;

import io.temporal.activity.ActivityInterface;

/**
 * Reads the business rules for one run. Called as a LOCAL activity: it runs in
 * the worker that runs the workflow, without a round trip through the task
 * queue, and its result is still recorded in the run's history - which is what
 * makes configuration safe to read from a workflow.
 */
@ActivityInterface
public interface OrderPolicyActivities {

    /** The rules a new run starts with. */
    OrderPolicy currentPolicy();
}
