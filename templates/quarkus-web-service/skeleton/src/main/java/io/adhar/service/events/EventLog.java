{%- if values.withKafka %}
package io.adhar.service.events;

import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedDeque;

import jakarta.enterprise.context.ApplicationScoped;

import org.eclipse.microprofile.reactive.messaging.Incoming;

/**
 * Consumes the topic (channel {@code events-in}, application.properties) and
 * keeps what THIS replica received most recently. The consumer group is the
 * service's name, so replicas share the topic's partitions.
 */
@ApplicationScoped
public class EventLog {

    private static final int RECENT = 20;

    private final Deque<String> received = new ConcurrentLinkedDeque<>();

    @Incoming("events-in")
    void onEvent(String payload) {
        received.addFirst(payload);
        while (received.size() > RECENT) {
            received.pollLast();
        }
    }

    /** Newest first. */
    public List<String> recent() {
        return new ArrayList<>(received);
    }
}
{%- endif %}
