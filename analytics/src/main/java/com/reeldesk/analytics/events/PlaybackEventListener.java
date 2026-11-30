package com.reeldesk.analytics.events;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.reeldesk.analytics.history.WatchHistoryService;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class PlaybackEventListener {

    private static final Logger log = LoggerFactory.getLogger(PlaybackEventListener.class);

    private final ObjectMapper mapper;
    private final WatchHistoryService history;

    public PlaybackEventListener(ObjectMapper mapper, WatchHistoryService history) {
        this.mapper = mapper;
        this.history = history;
    }

    @KafkaListener(topics = "${analytics.playback-topic}", groupId = "${spring.kafka.consumer.group-id}")
    public void onEvent(ConsumerRecord<String, String> record) {
        PlaybackEvent event;
        try {
            event = mapper.readValue(record.value(), PlaybackEvent.class);
        } catch (JsonProcessingException e) {
            throw new InvalidEventException("unparseable event: " + e.getOriginalMessage());
        }
        event.validate();
        WatchHistoryService.Outcome outcome = history.record(event);
        log.debug("event {} partition={} offset={} -> {}", event.eventId(), record.partition(), record.offset(), outcome);
    }
}
