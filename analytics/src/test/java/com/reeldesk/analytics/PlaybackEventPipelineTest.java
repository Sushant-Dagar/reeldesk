package com.reeldesk.analytics;

import com.reeldesk.analytics.history.WatchProgressDocument;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.kafka.test.utils.KafkaTestUtils;
import org.springframework.data.mongodb.core.MongoTemplate;

import java.time.Duration;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * Whole service wiring: embedded Kafka broker -> listener -> MongoDB, plus the dead-letter path.
 */
@SpringBootTest(properties = "spring.kafka.bootstrap-servers=${spring.embedded.kafka.brokers}")
@EmbeddedKafka(partitions = 6, topics = {"test.playback-events", "test.playback-events.DLT"})
class PlaybackEventPipelineTest {

    @Autowired KafkaTemplate<Object, Object> kafka;
    @Autowired MongoTemplate mongo;
    @Autowired EmbeddedKafkaBroker broker;

    @BeforeEach
    void clean() {
        mongo.dropCollection(WatchProgressDocument.class);
    }

    @Test
    void validEventEndsUpInMongo() {
        kafka.send("test.playback-events", "42", """
                {"eventId":"e-1","userId":42,"titleId":5,"episodeId":9,"positionSeconds":120,
                 "durationSeconds":1800,"occurredAt":"2026-11-30T10:00:00Z"}""");

        await().atMost(Duration.ofSeconds(20)).untilAsserted(() ->
                assertThat(mongo.findById("42:9", WatchProgressDocument.class))
                        .isNotNull()
                        .satisfies(d -> assertThat(d.positionSeconds()).isEqualTo(120)));
    }

    @Test
    void poisonMessageGoesToDeadLetterTopicWithoutBlockingThePartition() {
        Map<String, Object> props = KafkaTestUtils.consumerProps("dlt-reader", "true", broker);
        try (Consumer<String, String> dlt = new DefaultKafkaConsumerFactory<>(props,
                new StringDeserializer(), new StringDeserializer()).createConsumer()) {
            broker.consumeFromAnEmbeddedTopic(dlt, "test.playback-events.DLT");

            kafka.send("test.playback-events", "43", "{not json");
            kafka.send("test.playback-events", "43", """
                    {"eventId":"e-2","userId":43,"titleId":5,"episodeId":9,"positionSeconds":60,
                     "durationSeconds":1800,"occurredAt":"2026-11-30T10:00:00Z"}""");

            ConsumerRecord<String, String> dead = KafkaTestUtils.getSingleRecord(dlt, "test.playback-events.DLT",
                    Duration.ofSeconds(20));
            assertThat(dead.value()).isEqualTo("{not json");
            await().atMost(Duration.ofSeconds(20)).untilAsserted(() ->
                    assertThat(mongo.findById("43:9", WatchProgressDocument.class)).isNotNull());
        }
    }
}
