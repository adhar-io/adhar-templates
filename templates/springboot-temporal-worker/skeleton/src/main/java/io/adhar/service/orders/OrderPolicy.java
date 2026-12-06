package io.adhar.service.orders;

import java.math.BigDecimal;

/**
 * The business rules one run uses, read ONCE per run through a local activity
 * so they are recorded in its history (a workflow must not read configuration
 * directly: replaying it after a change would take a different path).
 *
 * @param approvalThreshold    orders at or above it wait for an approval
 * @param approvalTimeoutSeconds how long they wait before they are rejected
 * @param coolingOffSeconds    how long a paid order can still be cancelled
 */
public record OrderPolicy(BigDecimal approvalThreshold, long approvalTimeoutSeconds, long coolingOffSeconds) {
}
