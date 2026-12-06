package io.adhar.service.orders;

import io.temporal.activity.ActivityInterface;

/**
 * The saga's side effects. Activities are where a workflow touches the world:
 * each call is retried by Temporal until it succeeds or fails with a business
 * failure ({@link OrderFailures}), so every one of them must be IDEMPOTENT - the
 * implementation keys each call by the run, and a retry returns what the first
 * successful call returned.
 */
@ActivityInterface
public interface OrderActivities {

    /** Reserves the order's stock; returns the reservation id. Fails {@link OrderFailures#OUT_OF_STOCK}. */
    String reserveInventory(OrderRequest order);

    /** Compensation of {@link #reserveInventory}: releases the reservation. */
    void releaseInventory(OrderRequest order, String reservationId);

    /** Charges the customer; returns the payment id. Fails {@link OrderFailures#PAYMENT_DECLINED}. */
    String chargePayment(OrderRequest order);

    /** Compensation of {@link #chargePayment}: refunds the payment. */
    void refundPayment(OrderRequest order, String paymentId);

    /** Hands the reserved stock to the carrier; returns the tracking id. */
    String shipOrder(OrderRequest order, String reservationId);
}
