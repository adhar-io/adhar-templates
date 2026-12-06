package io.adhar.service.orders;

/**
 * The payload of the {@code cancelOrder} signal - a {@code DurableRunAction}'s
 * {@code spec.signal.payload} on the platform.
 *
 * @param reason why the customer cancelled
 */
public record CancelRequest(String reason) {
}
