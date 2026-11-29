package com.reeldesk.service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;

/**
 * Signs CDN paths the way token-auth CDNs expect: HMAC-SHA256 over "path:expiry",
 * so a manifest URL stops working after it expires and cannot be edited to point at another title.
 */
public final class UrlSigner {

    private final byte[] key;

    public UrlSigner(String signingKey) {
        if (signingKey == null || signingKey.length() < 16) {
            throw new IllegalStateException("playback signing key must be at least 16 characters");
        }
        this.key = signingKey.getBytes(StandardCharsets.UTF_8);
    }

    public String sign(String path, Instant expiresAt) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            byte[] digest = mac.doFinal((path + ":" + expiresAt.getEpochSecond()).getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA256 unavailable", e);
        }
    }

    public boolean verify(String path, long expiresEpochSecond, String signature, Instant now) {
        if (now.getEpochSecond() > expiresEpochSecond) {
            return false;
        }
        String expected = sign(path, Instant.ofEpochSecond(expiresEpochSecond));
        return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                signature.getBytes(StandardCharsets.UTF_8));
    }
}
