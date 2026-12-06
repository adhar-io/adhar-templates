package io.adhar.service.temporal;

import io.grpc.health.v1.HealthCheckResponse;
import io.temporal.serviceclient.WorkflowServiceStubs;
import io.temporal.worker.WorkerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.health.contributor.AbstractHealthIndicator;
import org.springframework.boot.health.contributor.Health;
import org.springframework.stereotype.Component;

/**
 * Readiness ({@code management.endpoint.health.group.readiness}): the frontend
 * answers and this pod's workers are polling. Not part of liveness - a Temporal
 * outage must not restart every worker in the cluster; they reconnect on their
 * own.
 */
@Component("temporal")
public class TemporalHealthIndicator extends AbstractHealthIndicator {

    private final ObjectProvider<WorkflowServiceStubs> stubs;
    private final ObjectProvider<WorkerFactory> workers;
    private final PlatformTemporalProperties properties;

    public TemporalHealthIndicator(ObjectProvider<WorkflowServiceStubs> stubs, ObjectProvider<WorkerFactory> workers,
                                   PlatformTemporalProperties properties) {
        super("Temporal is not reachable");
        this.stubs = stubs;
        this.workers = workers;
        this.properties = properties;
    }

    @Override
    protected void doHealthCheck(Health.Builder builder) {
        WorkflowServiceStubs service = stubs.getIfAvailable();
        if (service == null) {
            builder.unknown().withDetail("reason", "no Temporal client");
            return;
        }
        var health = service.healthCheck();
        builder.withDetail("frontend", health.getStatus().name())
                .withDetail("taskQueue", properties.taskQueue());
        WorkerFactory factory = workers.getIfAvailable();
        boolean polling = factory != null && factory.isStarted() && !factory.isShutdown();
        builder.withDetail("workersStarted", polling);
        if (health.getStatus() == HealthCheckResponse.ServingStatus.SERVING && polling) {
            builder.up();
        } else {
            builder.down();
        }
    }
}
