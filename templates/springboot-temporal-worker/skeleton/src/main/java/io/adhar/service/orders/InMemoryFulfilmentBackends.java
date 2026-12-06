package io.adhar.service.orders;

import java.math.BigDecimal;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * The SAMPLE backends: stock, payments and shipments kept in this pod's memory,
 * so the scaffolded worker runs end to end with nothing else deployed. Replace
 * it with clients of your real systems (see {@link FulfilmentBackends}); its
 * idempotency - one result per key, whatever the number of calls - is the part
 * to keep.
 */
@Component
public class InMemoryFulfilmentBackends implements FulfilmentBackends {

    /** Units of every SKU on hand when the pod starts. */
    static final int INITIAL_STOCK = 10_000;

    private final BigDecimal paymentLimit;
    private final Map<String, Integer> stock = new ConcurrentHashMap<>();
    private final Map<String, Reservation> reservations = new ConcurrentHashMap<>();
    private final Map<String, String> payments = new ConcurrentHashMap<>();
    private final Map<String, String> refunds = new ConcurrentHashMap<>();
    private final Map<String, String> shipments = new ConcurrentHashMap<>();

    public InMemoryFulfilmentBackends(OrderProperties properties) {
        this.paymentLimit = properties.paymentLimit();
    }

    @Override
    public synchronized String reserve(String key, String sku, int quantity) throws BusinessFailure {
        Reservation existing = reservations.get(key);
        if (existing != null) {
            return existing.id();
        }
        int onHand = stock.getOrDefault(sku, INITIAL_STOCK);
        if (quantity > onHand) {
            throw new BusinessFailure(OrderFailures.OUT_OF_STOCK, quantity + " x " + sku + " requested, " + onHand + " on hand");
        }
        stock.put(sku, onHand - quantity);
        Reservation r = new Reservation("res-" + key, sku, quantity);
        reservations.put(key, r);
        return r.id();
    }

    @Override
    public synchronized void release(String key, String reservationId) {
        Reservation r = reservations.remove(key);
        if (r != null && r.id().equals(reservationId)) {
            stock.merge(r.sku(), r.quantity(), Integer::sum);
        }
    }

    @Override
    public String charge(String key, String customerId, BigDecimal amount) throws BusinessFailure {
        if (amount.compareTo(paymentLimit) > 0) {
            throw new BusinessFailure(OrderFailures.PAYMENT_DECLINED, "a charge of " + amount + " exceeds the customer's limit");
        }
        return payments.computeIfAbsent(key, k -> "pay-" + k);
    }

    @Override
    public void refund(String key, String paymentId) {
        if (paymentId != null && paymentId.equals(payments.get(key))) {
            refunds.putIfAbsent(key, paymentId);
        }
    }

    @Override
    public String ship(String key, String reservationId) {
        return shipments.computeIfAbsent(key, k -> "trk-" + k);
    }

    /** Units of {@code sku} on hand now. */
    int onHand(String sku) {
        return stock.getOrDefault(sku, INITIAL_STOCK);
    }

    /** Whether the payment of the run {@code key} was refunded. */
    boolean refunded(String key) {
        return refunds.containsKey(key);
    }

    private record Reservation(String id, String sku, int quantity) {
    }
}
