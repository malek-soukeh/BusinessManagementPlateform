package com.businessmanagementplateform.backend.security;

import com.businessmanagementplateform.backend.entity.RevokedToken;
import com.businessmanagementplateform.backend.repository.RevokedTokenRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TokenRevocationServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-08T18:00:00Z");
    private static final String TOKEN = "header.payload.signature";
    /** SHA-256 of TOKEN, in hexadecimal. */
    private static final String TOKEN_HASH = TokenRevocationService.hash(TOKEN);

    @Mock
    private RevokedTokenRepository revokedTokens;

    private TokenRevocationService service;

    @BeforeEach
    void setUp() {
        service = new TokenRevocationService(revokedTokens, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void revoke_storesTheHashOfTheTokenNeverTheTokenItself() {
        Instant expiresAt = NOW.plusSeconds(3600);
        when(revokedTokens.existsById(TOKEN_HASH)).thenReturn(false);

        service.revoke(TOKEN, expiresAt);

        ArgumentCaptor<RevokedToken> saved = ArgumentCaptor.forClass(RevokedToken.class);
        verify(revokedTokens).save(saved.capture());
        assertThat(saved.getValue().getTokenHash()).isEqualTo(TOKEN_HASH).hasSize(64).doesNotContain("payload");
        assertThat(saved.getValue().getExpiresAt()).isEqualTo(expiresAt);
    }

    @Test
    void revoke_twiceDoesNothingMore() {
        when(revokedTokens.existsById(TOKEN_HASH)).thenReturn(true);

        service.revoke(TOKEN, NOW.plusSeconds(3600));

        verify(revokedTokens, never()).save(any());
    }

    @Test
    void isRevoked_looksTheHashUp() {
        when(revokedTokens.existsById(TOKEN_HASH)).thenReturn(true);
        when(revokedTokens.existsById(TokenRevocationService.hash("other.token.value"))).thenReturn(false);

        assertThat(service.isRevoked(TOKEN)).isTrue();
        assertThat(service.isRevoked("other.token.value")).isFalse();
    }

    @Test
    void purgeExpired_removesTheRowsOfExpiredTokens() {
        when(revokedTokens.deleteExpired(NOW)).thenReturn(3);

        service.purgeExpired();

        verify(revokedTokens).deleteExpired(NOW);
    }

    @Test
    void hash_isAStableHexadecimalSha256() {
        assertThat(TokenRevocationService.hash("abc"))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    }

    // ---------- validator plugged into the JWT decoder ----------

    private Jwt jwt() {
        return Jwt.withTokenValue(TOKEN).header("alg", "HS256").subject("user@techdistrib.tn")
                .issuedAt(NOW).expiresAt(NOW.plusSeconds(3600)).build();
    }

    @Test
    void validator_refusesARevokedTokenAsAnInvalidToken() {
        when(revokedTokens.existsById(TOKEN_HASH)).thenReturn(true);

        OAuth2TokenValidatorResult result = new NotRevokedTokenValidator(service).validate(jwt());

        assertThat(result.hasErrors()).isTrue();
        assertThat(result.getErrors()).first()
                .satisfies(error -> assertThat(error.getErrorCode()).isEqualTo(OAuth2ErrorCodes.INVALID_TOKEN));
    }

    @Test
    void validator_acceptsATokenThatWasNotRevoked() {
        when(revokedTokens.existsById(TOKEN_HASH)).thenReturn(false);

        assertThat(new NotRevokedTokenValidator(service).validate(jwt()).hasErrors()).isFalse();
    }
}
