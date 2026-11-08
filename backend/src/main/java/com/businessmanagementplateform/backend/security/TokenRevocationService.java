package com.businessmanagementplateform.backend.security;

import com.businessmanagementplateform.backend.entity.RevokedToken;
import com.businessmanagementplateform.backend.repository.RevokedTokenRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;

/**
 * Server-side logout of a stateless JWT: a token ended by a logout is refused until it expires.
 * The token itself is never stored, only its SHA-256 hash.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TokenRevocationService {

    private final RevokedTokenRepository revokedTokens;
    private final Clock clock;

    /** Ends the token. Revoking it twice does nothing more. */
    @Transactional
    public void revoke(String tokenValue, Instant expiresAt) {
        String hash = hash(tokenValue);
        if (!revokedTokens.existsById(hash)) {
            revokedTokens.save(RevokedToken.builder().tokenHash(hash).expiresAt(expiresAt).build());
        }
    }

    @Transactional(readOnly = true)
    public boolean isRevoked(String tokenValue) {
        return revokedTokens.existsById(hash(tokenValue));
    }

    /** An expired token is refused anyway: its row is no longer needed. Every hour. */
    @Scheduled(cron = "0 0 * * * *")
    @Transactional
    public void purgeExpired() {
        int removed = revokedTokens.deleteExpired(Instant.now(clock));
        if (removed > 0) {
            log.info("Expired revoked tokens purged: {}", removed);
        }
    }

    static String hash(String tokenValue) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(tokenValue.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is not available", ex);
        }
    }
}
