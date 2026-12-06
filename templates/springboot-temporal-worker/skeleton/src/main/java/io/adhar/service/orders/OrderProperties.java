package io.adhar.service.orders;

import java.math.BigDecimal;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * The sample's business rules ({@code app.orders.*} in application.properties).
 *
 * @param approvalThreshold orders at or above it wait for {@code approveOrder}
 * @param approvalTimeout   how long they wait before they are rejected
 * @param coolingOff        how long a paid order can still be cancelled
 * @param paymentLimit      the sample payment provider declines a charge above it
 */
@ConfigurationProperties("app.orders")
public record OrderProperties(
        @DefaultValue("1000") BigDecimal approvalThreshold,
        @DefaultValue("72h") Duration approvalTimeout,
        @DefaultValue("5m") Duration coolingOff,
        @DefaultValue("50000") BigDecimal paymentLimit) {
}
