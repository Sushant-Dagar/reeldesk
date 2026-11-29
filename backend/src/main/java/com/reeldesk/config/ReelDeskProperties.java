package com.reeldesk.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.List;

@ConfigurationProperties(prefix = "reeldesk")
public record ReelDeskProperties(Jwt jwt, Playback playback, Admin admin, List<String> corsOrigins, boolean seedDemo) {

    public record Jwt(String secret, Duration ttl, String issuer) {
    }

    public record Playback(String cdnBaseUrl, String signingKey, Duration ttl) {
    }

    public record Admin(String email, String password) {
    }
}
