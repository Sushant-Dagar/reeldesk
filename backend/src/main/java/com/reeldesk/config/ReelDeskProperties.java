package com.reeldesk.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.List;

@ConfigurationProperties(prefix = "reeldesk")
public record ReelDeskProperties(Jwt jwt, Playback playback, Admin admin, List<String> corsOrigins, boolean seedDemo,
                                 Analytics analytics) {

    public record Jwt(String secret, Duration ttl, String issuer) {
    }

    public record Playback(String cdnBaseUrl, String signingKey, Duration ttl) {
    }

    public record Admin(String email, String password) {
    }

    /**
     * @param enabled        when false the API runs standalone: events are dropped and continue-watching is empty
     * @param grpcTarget     analytics service address, e.g. {@code dns:///reeldesk-analytics:9090}
     * @param grpcDeadline   per-call deadline; continue-watching must never hold up a page for long
     * @param playbackTopic  Kafka topic for playback-progress events
     */
    public record Analytics(boolean enabled, String grpcTarget, Duration grpcDeadline, String playbackTopic) {
    }
}
