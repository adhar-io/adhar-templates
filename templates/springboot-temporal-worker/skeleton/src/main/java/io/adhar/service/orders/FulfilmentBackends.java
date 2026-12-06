package io.adhar.service.orders;

import java.math.BigDecimal;

/**
 * The systems an order touches: stock, payments, shipping. REPLACE the sample
 * implementation ({@link InMemoryFulfilmentBackends}) with clients of your own
 * systems; keep each call idempotent on {@code key} (the activity passes the
 * run's workflow id), because Temporal retries an activity whose result it did
 * not receive, and a retry must not reserve, charge or ship twice.
 */
public interface FulfilmentBackends {

    /** Reserves stock; returns the reservation id. */
    String reserve(String key, String sku, int quantity) throws BusinessFailure;

    /** Releases a reservation; releasing one twice, or one that never existed, is a no-op. */
    void release(String key, String reservationId);

    /** Charges the customer; returns the payment id. */
    String charge(String key, String customerId, BigDecimal amount) throws BusinessFailure;

    /** Refunds a payment; refunding one twice is a no-op. */
    void refund(String key, String paymentId);

    /** Ships a reservation; returns the tracking id. */
    String ship(String key, String reservationId);

    /**
     * A refusal no retry can change: no stock, a declined card.
     *
     * @param type one of {@link OrderFailures}
     */
    final class BusinessFailure extends Exception {
        private final String type;

        public BusinessFailure(String type, String message) {
            super(message);
            this.type = type;
        }

        public String type() {
            return type;
        }
    }
}
