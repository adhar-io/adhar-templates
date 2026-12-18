{%- if values.withKafka %}
package io.adhar.service.events;

import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import jakarta.inject.Inject;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.ServiceUnavailableException;

import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.eclipse.microprofile.reactive.messaging.Channel;
import org.eclipse.microprofile.reactive.messaging.Emitter;

import io.adhar.service.api.EventsApi;
import io.adhar.service.api.model.Published;

/**
 * Round-trips events through Kafka: {@code POST /events} produces to the topic
 * (channel {@code events-out}), {@link EventLog} consumes it, and
 * {@code GET /events} shows what this replica received most recently.
 */
public class EventResource implements EventsApi {

    @Inject
    @Channel("events-out")
    Emitter<String> events;

    @Inject
    EventLog log;

    @ConfigProperty(name = "mp.messaging.outgoing.events-out.topic")
    String topic;

    /** Answers once the broker has acknowledged the record (202, from the contract). */
    @Override
    public Published publish(String body) {
        if (body == null || body.isBlank()) {
            throw new BadRequestException("the request body is the event, and it is empty");
        }
        try {
            events.send(body).toCompletableFuture().get(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ServiceUnavailableException("interrupted while publishing");
        } catch (ExecutionException | TimeoutException e) {
            throw new ServiceUnavailableException("Kafka did not acknowledge the event: " + e.getMessage());
        }
        return new Published().topic(topic).status(Published.StatusEnum.SENT);
    }

    @Override
    public List<String> recent() {
        return log.recent();
    }
}
{%- endif %}
