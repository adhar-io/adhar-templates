package io.adhar.service.temporal;

import io.temporal.worker.WorkerFactory;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

/**
 * On shutdown (a rollout, a node drain) stop polling FIRST, then give the tasks
 * this pod already holds time to finish, before anything they depend on is
 * closed. A task that does not finish in time is not lost - Temporal hands it to
 * another worker once its timeout passes - but finishing it here is faster.
 * Keep {@code adhar.temporal.shutdown-timeout} below the pod's
 * terminationGracePeriodSeconds (60 s in deploy/base/deployment.yaml).
 */
@Component
public class GracefulWorkerShutdown implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(GracefulWorkerShutdown.class);

    private final ObjectProvider<WorkerFactory> workers;
    private final Duration timeout;
    private volatile boolean running;

    public GracefulWorkerShutdown(ObjectProvider<WorkerFactory> workers,
                                  @Value("${adhar.temporal.shutdown-timeout:45s}") Duration timeout) {
        this.workers = workers;
        this.timeout = timeout;
    }

    @Override
    public void start() {
        running = true;
    }

    @Override
    public void stop() {
        running = false;
        WorkerFactory factory = workers.getIfAvailable();
        if (factory == null || !factory.isStarted() || factory.isShutdown()) {
            return;
        }
        log.info("Temporal: stopped polling; waiting up to {} for running tasks", timeout);
        factory.shutdown();
        factory.awaitTermination(timeout.toMillis(), TimeUnit.MILLISECONDS);
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    /** Stops before every lifecycle bean at a lower phase: the web server, the client. */
    @Override
    public int getPhase() {
        return Integer.MAX_VALUE - 1000;
    }
}
