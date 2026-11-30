package com.reeldesk.watch;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.reeldesk.config.ReelDeskProperties;
import com.reeldesk.grpc.analytics.v1.WatchHistoryGrpc;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.retry.RetryRegistry;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.micrometer.core.instrument.MeterRegistry;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;

import java.util.List;

@Configuration
public class AnalyticsConfig {

    /** Wiring used when the analytics service, Kafka and the gRPC endpoint are deployed. */
    @Configuration
    @ConditionalOnProperty(name = "reeldesk.analytics.enabled", havingValue = "true")
    static class Enabled {

        @Bean
        NewTopic playbackEventsTopic(ReelDeskProperties props) {
            return TopicBuilder.name(props.analytics().playbackTopic()).partitions(6).replicas(1).build();
        }

        @Bean
        PlaybackEventPublisher kafkaPlaybackEventPublisher(KafkaTemplate<String, String> kafka, ObjectMapper mapper,
                                                           ReelDeskProperties props, MeterRegistry meters) {
            return new KafkaPlaybackEventPublisher(kafka, mapper, props.analytics().playbackTopic(), meters);
        }

        @Bean(destroyMethod = "shutdown")
        ManagedChannel analyticsChannel(ReelDeskProperties props) {
            // dns:/// + round_robin spreads calls over every analytics pod behind a headless Service
            return ManagedChannelBuilder.forTarget(props.analytics().grpcTarget())
                    .defaultLoadBalancingPolicy("round_robin")
                    .usePlaintext()
                    .build();
        }

        @Bean
        WatchHistoryClient grpcWatchHistoryClient(ManagedChannel analyticsChannel, ReelDeskProperties props,
                                                  CircuitBreakerRegistry breakers, RetryRegistry retries,
                                                  MeterRegistry meters) {
            return new GrpcWatchHistoryClient(WatchHistoryGrpc.newBlockingStub(analyticsChannel),
                    props.analytics().grpcDeadline(), breakers.circuitBreaker("analytics"),
                    retries.retry("analytics"), meters);
        }
    }

    /** Standalone mode (tests, local dev without Kafka): the API keeps working without analytics. */
    @Configuration
    @ConditionalOnProperty(name = "reeldesk.analytics.enabled", havingValue = "false", matchIfMissing = true)
    static class Disabled {

        @Bean
        PlaybackEventPublisher noopPlaybackEventPublisher() {
            return event -> { };
        }

        @Bean
        WatchHistoryClient emptyWatchHistoryClient() {
            return (userId, limit) -> new WatchHistoryClient.Result(List.of(), false);
        }
    }
}
