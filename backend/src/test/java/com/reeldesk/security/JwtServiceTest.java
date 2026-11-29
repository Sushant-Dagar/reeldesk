package com.reeldesk.security;

import com.reeldesk.domain.AppUser;
import com.reeldesk.domain.Role;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static final String SECRET = "unit-test-secret-unit-test-secret-0123456789";
    private final Instant t0 = Instant.parse("2026-01-01T10:00:00Z");

    private AppUser user() {
        AppUser u = new AppUser("editor@reeldesk.test", "hash", "Editor", Role.EDITOR, t0);
        ReflectionTestUtils.setField(u, "id", 7L);
        return u;
    }

    @Test
    void issuedTokenRoundTrips() {
        JwtService jwt = new JwtService(SECRET, Duration.ofHours(1), "reeldesk", Clock.fixed(t0, ZoneOffset.UTC));
        JwtService.IssuedToken issued = jwt.issue(user());

        JwtPrincipal p = jwt.verify(issued.token());
        assertThat(p.userId()).isEqualTo(7L);
        assertThat(p.email()).isEqualTo("editor@reeldesk.test");
        assertThat(p.role()).isEqualTo(Role.EDITOR);
        assertThat(issued.expiresAt()).isEqualTo(t0.plus(Duration.ofHours(1)));
    }

    @Test
    void expiredTokenIsRejected() {
        String token = new JwtService(SECRET, Duration.ofMinutes(5), "reeldesk", Clock.fixed(t0, ZoneOffset.UTC))
                .issue(user()).token();
        JwtService later = new JwtService(SECRET, Duration.ofMinutes(5), "reeldesk",
                Clock.fixed(t0.plus(Duration.ofMinutes(10)), ZoneOffset.UTC));
        assertThatThrownBy(() -> later.verify(token)).isInstanceOf(ExpiredJwtException.class);
    }

    @Test
    void tokenSignedWithAnotherKeyIsRejected() {
        Clock clock = Clock.fixed(t0, ZoneOffset.UTC);
        String token = new JwtService("another-secret-another-secret-0123456789", Duration.ofHours(1), "reeldesk", clock)
                .issue(user()).token();
        JwtService jwt = new JwtService(SECRET, Duration.ofHours(1), "reeldesk", clock);
        assertThatThrownBy(() -> jwt.verify(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void shortSecretFailsFast() {
        assertThatThrownBy(() -> new JwtService("too-short", Duration.ofHours(1), "reeldesk", Clock.systemUTC()))
                .isInstanceOf(IllegalStateException.class);
    }
}
