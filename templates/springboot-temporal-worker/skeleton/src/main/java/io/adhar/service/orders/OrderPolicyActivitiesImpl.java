package io.adhar.service.orders;

import io.temporal.spring.boot.ActivityImpl;
import org.springframework.stereotype.Component;

/** {@link OrderPolicyActivities} from {@code app.orders.*}. */
@Component
@ActivityImpl(taskQueues = "${adhar.temporal.task-queue}")
public class OrderPolicyActivitiesImpl implements OrderPolicyActivities {

    private final OrderProperties properties;

    public OrderPolicyActivitiesImpl(OrderProperties properties) {
        this.properties = properties;
    }

    @Override
    public OrderPolicy currentPolicy() {
        return new OrderPolicy(
                properties.approvalThreshold(),
                properties.approvalTimeout().toSeconds(),
                properties.coolingOff().toSeconds());
    }
}
