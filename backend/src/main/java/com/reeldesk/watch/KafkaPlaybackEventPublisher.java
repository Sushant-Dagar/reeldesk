package com.reeldesk.watch;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;

/**
 * Publishes to Kafka keyed by user id, so one viewer's events stay ordered on one partition.
 * The producer runs with acks=all and idempotence on (see application.yml), so broker retries
 * do not create duplicates; the consumer is idempotent anyway.
 */
public class KafkaPlaybackEventPublisher implements PlaybackEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(KafkaPlaybackEventPublisher.class);

    private final KafkaTemplate<String, String> kafka;
    private final ObjectMapper mapper;
    private final String topic;
    private final Counter sent;
    private final Counter failed;

    public KafkaPlaybackEventPublisher(KafkaTemplate<String, String> kafka, ObjectMapper mapper, String topic,
                                       MeterRegistry meters) {
        this.kafka = kafka;
        this.mapper = mapper;
        this.topic = topic;
        this.sent = meters.counter("reeldesk.playback.events", "result", "sent");
        this.failed = meters.counter("reeldesk.playback.events", "result", "failed");
    }

    @Override
    public void publish(PlaybackEvent event) {
        String json;
        try {
            json = mapper.writeValueAsString(event);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("cannot serialise playback event", e);
        }
        kafka.send(topic, String.valueOf(event.userId()), json).whenComplete((result, error) -> {
            if (error == null) {
                sent.increment();
            } else {
                failed.increment();
                log.warn("playback event {} not delivered: {}", event.eventId(), error.toString());
            }
        });
    }
}
