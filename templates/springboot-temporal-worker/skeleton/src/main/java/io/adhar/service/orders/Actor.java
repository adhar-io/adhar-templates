package io.adhar.service.orders;

import java.util.List;

/**
 * A person, as the platform authenticated them. When someone approves through
 * the platform (a {@code DurableApproval} object in the order's namespace), the
 * API server and the platform's admission policy have already checked that this
 * IS the caller; the workflow decides only whether that person may decide.
 *
 * @param username the Kubernetes username, e.g. {@code oidc:jane@example.com}
 * @param groups   their groups, e.g. {@code oidc:ws-team-acme.orders}
 */
public record Actor(String username, List<String> groups) {
}
