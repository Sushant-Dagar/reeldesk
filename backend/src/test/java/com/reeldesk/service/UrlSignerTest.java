package com.reeldesk.service;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UrlSignerTest {

    private final UrlSigner signer = new UrlSigner("unit-test-signing-key");
    private final Instant now = Instant.parse("2026-01-01T00:00:00Z");

    @Test
    void validSignatureVerifies() {
        Instant exp = now.plusSeconds(600);
        String sig = signer.sign("/titles/1/master.m3u8", exp);
        assertThat(signer.verify("/titles/1/master.m3u8", exp.getEpochSecond(), sig, now)).isTrue();
    }

    @Test
    void tamperedPathOrExpiryFails() {
        Instant exp = now.plusSeconds(600);
        String sig = signer.sign("/titles/1/master.m3u8", exp);
        assertThat(signer.verify("/titles/2/master.m3u8", exp.getEpochSecond(), sig, now)).isFalse();
        assertThat(signer.verify("/titles/1/master.m3u8", exp.getEpochSecond() + 3600, sig, now)).isFalse();
    }

    @Test
    void expiredSignatureFails() {
        Instant exp = now.plusSeconds(60);
        String sig = signer.sign("/a.m3u8", exp);
        assertThat(signer.verify("/a.m3u8", exp.getEpochSecond(), sig, now.plusSeconds(61))).isFalse();
    }

    @Test
    void rejectsShortKey() {
        assertThatThrownBy(() -> new UrlSigner("short")).isInstanceOf(IllegalStateException.class);
    }
}
