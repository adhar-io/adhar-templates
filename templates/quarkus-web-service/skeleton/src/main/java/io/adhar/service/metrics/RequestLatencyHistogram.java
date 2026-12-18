package io.adhar.service.metrics;

import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;

import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.config.MeterFilter;
import io.micrometer.core.instrument.distribution.DistributionStatisticConfig;

/**
 * Publishes {@code http.server.requests} as a histogram, so /q/metrics carries
 * the {@code http_server_requests_seconds_bucket} series the catalog Metrics tab
 * and the per-application Grafana dashboard draw p50/p95 from (Micrometer emits
 * only count/sum/max by default). The same buckets reach the OTLP registry.
 */
@Singleton
public class RequestLatencyHistogram {

    @Produces
    @Singleton
    public MeterFilter httpServerRequestsHistogram() {
        return new MeterFilter() {
            @Override
            public DistributionStatisticConfig configure(Meter.Id id, DistributionStatisticConfig config) {
                if (id.getName().equals("http.server.requests")) {
                    return DistributionStatisticConfig.builder()
                            .percentilesHistogram(true)
                            .build()
                            .merge(config);
                }
                return config;
            }
        };
    }
}
