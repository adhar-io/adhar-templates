package io.adhar.service.orders;

/**
 * How an order ended, when it ended as a business outcome: completed, rejected
 * by its approver (or by the approval timing out) or cancelled by the customer.
 * A failure to fulfil it - a declined payment, no stock - FAILS the run instead,
 * after compensating, so the platform reports the run as failed.
 *
 * @param orderId       the order
 * @param status        COMPLETED, REJECTED or CANCELLED
 * @param reservationId the stock reservation, released again unless COMPLETED
 * @param paymentId     the charge, refunded again unless COMPLETED (null if never charged)
 * @param trackingId    the shipment (COMPLETED only)
 * @param decidedBy     who approved or rejected it, when it needed an approval
 * @param reason        why it did not complete
 */
public record OrderResult(
        String orderId,
        OrderStatus status,
        String reservationId,
        String paymentId,
        String trackingId,
        String decidedBy,
        String reason) {
}
