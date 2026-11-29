package com.reeldesk.security;

import com.reeldesk.config.ReelDeskProperties;
import com.reeldesk.domain.AppUser;
import com.reeldesk.domain.Role;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;

@Service
public class JwtService {

    private final SecretKey key;
    private final Duration ttl;
    private final String issuer;
    private final Clock clock;

    @Autowired
    public JwtService(ReelDeskProperties properties, Clock clock) {
        this(properties.jwt().secret(), properties.jwt().ttl(), properties.jwt().issuer(), clock);
    }

    JwtService(String secret, Duration ttl, String issuer, Clock clock) {
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) {
            throw new IllegalStateException("reeldesk.jwt.secret must be at least 32 bytes for HS256");
        }
        this.key = Keys.hmacShaKeyFor(bytes);
        this.ttl = ttl;
        this.issuer = issuer;
        this.clock = clock;
    }

    public IssuedToken issue(AppUser user) {
        Instant now = clock.instant();
        Instant expiresAt = now.plus(ttl);
        String token = Jwts.builder()
                .issuer(issuer)
                .subject(user.getEmail())
                .claim("role", user.getRole().name())
                .claim("uid", user.getId())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt))
                .signWith(key)
                .compact();
        return new IssuedToken(token, expiresAt);
    }

    /** Returns the verified principal, or throws {@link JwtException} when the token is invalid or expired. */
    public JwtPrincipal verify(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(key)
                .requireIssuer(issuer)
                .clock(() -> Date.from(clock.instant()))
                .build()
                .parseSignedClaims(token)
                .getPayload();
        Number uid = claims.get("uid", Number.class);
        Role role = Role.valueOf(claims.get("role", String.class));
        return new JwtPrincipal(uid == null ? null : uid.longValue(), claims.getSubject(), role);
    }

    public record IssuedToken(String token, Instant expiresAt) {
    }
}
