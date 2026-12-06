package io.adhar.service.orders;

import io.temporal.failure.ApplicationFailure;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * The saga's activities as a test double: it records every call (the order of
 * steps and compensations is what a saga test asserts) and fails on request,
 * transiently or with a business refusal.
 */
class RecordingActivities implements OrderActivities {

    final List<String> calls = new CopyOnWriteArrayList<>();
    final AtomicInteger reserveAttempts = new AtomicInteger();
    volatile int transientReserveFailures;
    volatile boolean declinePayment;
    volatile boolean outOfStock;

    @Override
    public String reserveInventory(OrderRequest order) {
        if (reserveAttempts.incrementAndGet() <= transientReserveFailures) {
            throw new IllegalStateException("inventory service unavailable");
        }
        if (outOfStock) {
            throw ApplicationFailure.newNonRetryableFailure("no " + order.sku() + " left", OrderFailures.OUT_OF_STOCK);
        }
        calls.add("reserve");
        return "res-1";
    }

    @Override
    public void releaseInventory(OrderRequest order, String reservationId) {
        calls.add("release:" + reservationId);
    }

    @Override
    public String chargePayment(OrderRequest order) {
        if (declinePayment) {
            throw ApplicationFailure.newNonRetryableFailure("card declined", OrderFailures.PAYMENT_DECLINED);
        }
        calls.add("charge");
        return "pay-1";
    }

    @Override
    public void refundPayment(OrderRequest order, String paymentId) {
        calls.add("refund:" + paymentId);
    }

    @Override
    public String shipOrder(OrderRequest order, String reservationId) {
        calls.add("ship");
        return "trk-1";
    }
}
