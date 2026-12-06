package io.adhar.service.orders;

import java.math.BigDecimal;

/**
 * What starts an order: the workflow's only argument. It arrives as JSON from
 * whoever starts the run - a {@code DurableRun}'s {@code spec.input}, a canvas
 * {@code workflow:} task's {@code input}, or a client in code - so it is
 * validated by the workflow before anything happens, and its schema is declared
 * in {@code deploy/base/durableworker.yaml} for the Console's start form.
 *
 * @param orderId    the business key; the platform's run ids are separate
 * @param customerId who ordered
 * @param sku        what was ordered
 * @param quantity   how many, at least one
 * @param amount     the order's value; at or above the approval threshold it waits for an approval
 */
public record OrderRequest(String orderId, String customerId, String sku, int quantity, BigDecimal amount) {
}
