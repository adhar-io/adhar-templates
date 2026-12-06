package io.adhar.service.orders;

/**
 * The argument of the {@code approveOrder} Update, in the shape the platform
 * hands a code-first run's approval Update (design 0029 §7.6:
 * {@code {actor, decision, comment}}).
 *
 * @param actor    who decided
 * @param decision {@code approve} or {@code reject}
 * @param comment  optional, recorded in the run's history
 */
public record ApprovalDecision(Actor actor, String decision, String comment) {

    /** The decision that lets the order go ahead. */
    public static final String APPROVE = "approve";
    /** The decision that stops it. */
    public static final String REJECT = "reject";

    boolean approved() {
        return APPROVE.equals(decision);
    }
}
