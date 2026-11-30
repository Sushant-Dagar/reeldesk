package com.reeldesk.analytics.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param playbackTopic Kafka topic the catalog API publishes playback progress to
 * @param grpcPort      port of the gRPC server (separate from the HTTP port used for health and metrics)
 */
@ConfigurationProperties(prefix = "analytics")
public record AnalyticsProperties(String playbackTopic, int grpcPort) {
}
