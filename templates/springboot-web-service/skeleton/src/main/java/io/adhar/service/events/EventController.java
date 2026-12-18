{%- if values.withKafka %}
package io.adhar.service.events;

import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedDeque;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.web.bind.annotation.RestController;

import io.adhar.service.api.EventsApi;
import io.adhar.service.api.model.Published;

/**
 * Round-trips events through Kafka: {@code POST /events} produces to the topic,
 * the {@link KafkaListener} below consumes it, and {@code GET /events} shows
 * what this replica received most recently. The paths, media types and statuses
 * are the {@code events} operations of api/openapi.yaml (the generated {@link EventsApi}).
 */
@RestController
public class EventController implements EventsApi {

    private static final int RECENT = 20;

    private final KafkaTemplate<String, String> kafka;
    private final String topic;
    private final Deque<String> received = new ConcurrentLinkedDeque<>();

    public EventController(KafkaTemplate<String, String> kafka,
                           @Value("${app.kafka.topic}") String topic) {
        this.kafka = kafka;
        this.topic = topic;
    }

    @Override
    public Published publish(String payload) {
        kafka.send(topic, payload);
        return new Published(topic, Published.StatusEnum.SENT);
    }

    @Override
    public List<String> recent() {
        return new ArrayList<>(received);
    }

    @KafkaListener(topics = "${app.kafka.topic}")
    void onEvent(String payload) {
        received.addFirst(payload);
        while (received.size() > RECENT) {
            received.pollLast();
        }
    }
}
{%- endif %}
