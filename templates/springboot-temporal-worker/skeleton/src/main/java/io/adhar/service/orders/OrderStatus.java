package io.adhar.service.orders;

/** Where an order is. The {@code status} query answers it at any time. */
public enum OrderStatus {
    /** Validated; stock is being reserved. */
    RECEIVED,
    /** Reserved, and at or above the approval threshold: waiting for {@code approveOrder}. */
    AWAITING_APPROVAL,
    /** Taking payment. */
    CHARGING,
    /** Paid; the customer may still cancel until the cooling-off timer fires. */
    COOLING_OFF,
    /** Shipping: too late to cancel. */
    SHIPPING,
    /** Shipped. */
    COMPLETED,
    /** Rejected by its approver, or not approved in time; compensated. */
    REJECTED,
    /** Cancelled by the customer; compensated. */
    CANCELLED,
    /** Could not be fulfilled; compensated, and the run failed. */
    FAILED
}
