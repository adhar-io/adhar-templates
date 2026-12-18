{%- if values.withTemporal %}
package io.adhar.service.temporal;

import java.util.concurrent.TimeUnit;

import jakarta.inject.Inject;

import org.eclipse.microprofile.health.HealthCheck;
import org.eclipse.microprofile.health.HealthCheckResponse;
import org.eclipse.microprofile.health.Readiness;

import io.temporal.api.workflowservice.v1.GetSystemInfoRequest;
import io.temporal.serviceclient.WorkflowServiceStubs;

/**
 * Whether the Temporal frontend answers this service's client, on
 * /q/health/ready (and in the Dev UI's health panel). Not on the Rollout's
 * probes: a Temporal outage must not take the service's other endpoints down.
 */
@Readiness
public class TemporalHealthCheck implements HealthCheck {

    @Inject
    WorkflowServiceStubs stubs;

    @Override
    public HealthCheckResponse call() {
        var check = HealthCheckResponse.named("Temporal client");
        try {
            var info = stubs.blockingStub().withDeadlineAfter(5, TimeUnit.SECONDS)
                    .getSystemInfo(GetSystemInfoRequest.getDefaultInstance());
            return check.up().withData("serverVersion", info.getServerVersion()).build();
        } catch (RuntimeException e) {
            return check.down().withData("error", String.valueOf(e.getMessage())).build();
        }
    }
}
{%- endif %}
