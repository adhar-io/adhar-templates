package io.adhar.service.orders;

/**
 * Failure types that are BUSINESS outcomes: retrying cannot change them, so the
 * activities raise them as non-retryable and the workflow compensates at once.
 * Every other failure is retried by the activity retry policy.
 */
public final class OrderFailures {
    /** The order itself is malformed. */
    public static final String INVALID_ORDER = "InvalidOrder";
    /** Not enough stock to reserve. */
    public static final String OUT_OF_STOCK = "OutOfStock";
    /** The payment provider refused the charge. */
    public static final String PAYMENT_DECLINED = "PaymentDeclined";
    /** The run's own failure type once it has compensated. */
    public static final String ORDER_FAILED = "OrderFailed";

    private OrderFailures() {
    }
}
