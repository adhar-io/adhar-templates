package io.adhar.service.orders;

import io.temporal.activity.Activity;
import io.temporal.failure.ApplicationFailure;
import io.temporal.spring.boot.ActivityImpl;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * The saga's activities, over {@link FulfilmentBackends}. Each call is keyed by
 * the run's workflow id, so a retried call - the worker died after the backend
 * answered, the answer was lost on the network - returns the same reservation,
 * payment or shipment instead of making a second one. A business refusal becomes
 * a NON-retryable failure: retrying a declined card does not make it go through.
 */
@Component
@ActivityImpl(taskQueues = "${adhar.temporal.task-queue}")
public class OrderActivitiesImpl implements OrderActivities {

    private static final Logger log = LoggerFactory.getLogger(OrderActivitiesImpl.class);

    private final FulfilmentBackends backends;

    public OrderActivitiesImpl(FulfilmentBackends backends) {
        this.backends = backends;
    }

    @Override
    public String reserveInventory(OrderRequest order) {
        try {
            String id = backends.reserve(key(), order.sku(), order.quantity());
            log.info("order {}: reserved {} x {} as {}", order.orderId(), order.quantity(), order.sku(), id);
            return id;
        } catch (FulfilmentBackends.BusinessFailure e) {
            throw refusal(e);
        }
    }

    @Override
    public void releaseInventory(OrderRequest order, String reservationId) {
        backends.release(key(), reservationId);
        log.info("order {}: released reservation {}", order.orderId(), reservationId);
    }

    @Override
    public String chargePayment(OrderRequest order) {
        try {
            String id = backends.charge(key(), order.customerId(), order.amount());
            log.info("order {}: charged {} as {}", order.orderId(), order.amount(), id);
            return id;
        } catch (FulfilmentBackends.BusinessFailure e) {
            throw refusal(e);
        }
    }

    @Override
    public void refundPayment(OrderRequest order, String paymentId) {
        backends.refund(key(), paymentId);
        log.info("order {}: refunded payment {}", order.orderId(), paymentId);
    }

    @Override
    public String shipOrder(OrderRequest order, String reservationId) {
        String tracking = backends.ship(key(), reservationId);
        log.info("order {}: shipped as {}", order.orderId(), tracking);
        return tracking;
    }

    /** The idempotency key of this call: the run's workflow id (one order per run). */
    private static String key() {
        return Activity.getExecutionContext().getInfo().getWorkflowId();
    }

    private static ApplicationFailure refusal(FulfilmentBackends.BusinessFailure e) {
        return ApplicationFailure.newNonRetryableFailure(e.getMessage(), e.type());
    }
}
