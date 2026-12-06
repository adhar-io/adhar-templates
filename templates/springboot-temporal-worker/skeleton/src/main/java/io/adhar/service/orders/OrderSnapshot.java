package io.adhar.service.orders;

/**
 * The answer to the {@code status} query: read-only, answered from the
 * workflow's state, recorded nowhere.
 *
 * @param status           where the order is
 * @param approvalRequired whether it is (or was) above the approval threshold
 * @param decidedBy        who decided its approval, if anyone has
 * @param reason           why it stopped, once it has
 */
public record OrderSnapshot(OrderStatus status, boolean approvalRequired, String decidedBy, String reason) {
}
