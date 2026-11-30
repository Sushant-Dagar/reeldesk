package com.reeldesk.analytics.config;

import com.reeldesk.analytics.events.InvalidEventException;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.TopicPartition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.ExponentialBackOff;

@Configuration
public class KafkaConfig {

    @Bean
    NewTopic playbackTopic(AnalyticsProperties props) {
        return TopicBuilder.name(props.playbackTopic()).partitions(6).replicas(1).build();
    }

    @Bean
    NewTopic playbackDeadLetterTopic(AnalyticsProperties props) {
        // same partition count so the recoverer can keep each record on its original partition number
        return TopicBuilder.name(props.playbackTopic() + ".DLT").partitions(6).replicas(1).build();
    }

    /**
     * Transient failures (MongoDB briefly unavailable) are retried with exponential back-off;
     * after that, or immediately for invalid events, the record goes to {@code <topic>.DLT}
     * so one poison message never blocks the partition.
     */
    @Bean
    DefaultErrorHandler kafkaErrorHandler(KafkaTemplate<Object, Object> template, AnalyticsProperties props) {
        ExponentialBackOff backOff = new ExponentialBackOff(200, 2.0);
        backOff.setMaxElapsedTime(5_000);
        // explicit destination: the topic is pre-created (auto-create is off in the cluster)
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(template,
                (record, ex) -> new TopicPartition(props.playbackTopic() + ".DLT", record.partition()));
        DefaultErrorHandler handler = new DefaultErrorHandler(recoverer, backOff);
        handler.addNotRetryableExceptions(InvalidEventException.class);
        return handler;
    }
}
