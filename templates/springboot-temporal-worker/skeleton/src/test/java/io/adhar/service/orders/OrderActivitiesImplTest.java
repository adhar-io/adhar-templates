package io.adhar.service.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.temporal.failure.ActivityFailure;
import io.temporal.failure.ApplicationFailure;
import io.temporal.testing.TestActivityEnvironment;
import java.math.BigDecimal;
import java.time.Duration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * The activities over the sample backends, in Temporal's activity test
 * environment: every call is idempotent on the run, and a business refusal is a
 * non-retryable failure of the type the workflow's retry policy names.
 */
class OrderActivitiesImplTest {

    private static final OrderProperties PROPERTIES =
            new OrderProperties(new BigDecimal("1000"), Duration.ofHours(72), Duration.ofMinutes(5), new BigDecimal("50000"));

    private TestActivityEnvironment env;
    private InMemoryFulfilmentBackends backends;
    private OrderActivities activities;

    @BeforeEach
    void start() {
        env = TestActivityEnvironment.newInstance();
        backends = new InMemoryFulfilmentBackends(PROPERTIES);
        env.registerActivitiesImplementations(new OrderActivitiesImpl(backends));
        activities = env.newActivityStub(OrderActivities.class);
    }

    @AfterEach
    void stop() {
        env.close();
    }

    @Test
    void aRetriedCallReturnsWhatTheFirstReturnedAndTakesStockOnce() {
        OrderRequest order = new OrderRequest("o-1", "c-1", "SKU-1", 3, new BigDecimal("10"));

        String first = activities.reserveInventory(order);
        String retried = activities.reserveInventory(order);

        assertThat(retried).isEqualTo(first);
        assertThat(backends.onHand("SKU-1")).isEqualTo(InMemoryFulfilmentBackends.INITIAL_STOCK - 3);
        assertThat(activities.chargePayment(order)).isEqualTo(activities.chargePayment(order));
        assertThat(activities.shipOrder(order, first)).isEqualTo(activities.shipOrder(order, first)).startsWith("trk-");
    }

    @Test
    void compensationsUndoTheirStepAndAreSafeToRepeat() {
        OrderRequest order = new OrderRequest("o-2", "c-1", "SKU-2", 5, new BigDecimal("10"));
        String reservation = activities.reserveInventory(order);
        String payment = activities.chargePayment(order);

        activities.refundPayment(order, payment);
        activities.refundPayment(order, payment);
        activities.releaseInventory(order, reservation);
        activities.releaseInventory(order, reservation);

        assertThat(backends.onHand("SKU-2")).isEqualTo(InMemoryFulfilmentBackends.INITIAL_STOCK);
        assertThat(backends.refunded(key())).isTrue();
    }

    @Test
    void tooMuchStockIsANonRetryableRefusal() {
        OrderRequest order = new OrderRequest("o-3", "c-1", "SKU-3", InMemoryFulfilmentBackends.INITIAL_STOCK + 1, BigDecimal.TEN);

        assertThatThrownBy(() -> activities.reserveInventory(order))
                .isInstanceOf(ActivityFailure.class)
                .cause().isInstanceOfSatisfying(ApplicationFailure.class, f -> {
                    assertThat(f.getType()).isEqualTo(OrderFailures.OUT_OF_STOCK);
                    assertThat(f.isNonRetryable()).isTrue();
                });
    }

    @Test
    void aChargeAboveTheLimitIsDeclined() {
        OrderRequest order = new OrderRequest("o-4", "c-1", "SKU-4", 1, new BigDecimal("50000.01"));

        assertThatThrownBy(() -> activities.chargePayment(order))
                .isInstanceOf(ActivityFailure.class)
                .cause().isInstanceOfSatisfying(ApplicationFailure.class,
                        f -> assertThat(f.getType()).isEqualTo(OrderFailures.PAYMENT_DECLINED));
    }

    @Test
    void thePolicyIsTheConfiguredRules() {
        OrderPolicy policy = new OrderPolicyActivitiesImpl(PROPERTIES).currentPolicy();

        assertThat(policy).isEqualTo(new OrderPolicy(new BigDecimal("1000"), 72 * 3600, 300));
    }

    /** The test environment's workflow id: the key every call above was made under. */
    private static String key() {
        return "test-workflow-id";
    }
}
