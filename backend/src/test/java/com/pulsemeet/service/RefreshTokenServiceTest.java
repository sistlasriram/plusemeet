package com.pulsemeet.service;

import com.pulsemeet.exception.UnauthorizedException;
import com.pulsemeet.model.RefreshToken;
import com.pulsemeet.repository.RefreshTokenRepository;
import com.pulsemeet.security.TokenHashUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RefreshTokenServiceTest {

    @Mock
    private RefreshTokenRepository refreshTokenRepository;

    private RefreshTokenService refreshTokenService;

    @BeforeEach
    void setUp() {
        refreshTokenService = new RefreshTokenService(refreshTokenRepository, 604800000L);
    }

    @Test
    void issueRefreshToken_storesHashedTokenNotRaw() {
        when(refreshTokenRepository.save(any(RefreshToken.class))).thenAnswer(inv -> inv.getArgument(0));

        String raw = refreshTokenService.issueRefreshToken("user-1");

        assertThat(raw).isNotBlank();
        verify(refreshTokenRepository).save(argThat(saved ->
                saved.getUserId().equals("user-1")
                        && saved.getTokenHash().equals(TokenHashUtil.sha256Hex(raw))
                        && !saved.getTokenHash().equals(raw)
                        && !saved.isRevoked()
        ));
    }

    @Test
    void rotateRefreshToken_revokesOldAndIssuesNew() {
        String raw = "raw-token-1";
        RefreshToken existing = new RefreshToken();
        existing.setUserId("user-1");
        existing.setFamilyId("fam-1");
        existing.setTokenHash(TokenHashUtil.sha256Hex(raw));
        existing.setExpiresAt(Instant.now().plus(1, ChronoUnit.DAYS));
        existing.setRevoked(false);

        when(refreshTokenRepository.findByTokenHash(TokenHashUtil.sha256Hex(raw)))
                .thenReturn(Optional.of(existing));
        when(refreshTokenRepository.save(any(RefreshToken.class))).thenAnswer(inv -> inv.getArgument(0));

        RefreshTokenService.RotationResult result = refreshTokenService.rotateRefreshToken(raw);

        assertThat(result.userId()).isEqualTo("user-1");
        assertThat(result.newRefreshToken()).isNotEqualTo(raw);
        assertThat(existing.isRevoked()).isTrue();
        assertThat(existing.getReplacedByTokenHash()).isEqualTo(TokenHashUtil.sha256Hex(result.newRefreshToken()));
        verify(refreshTokenRepository, times(2)).save(any(RefreshToken.class));
    }

    @Test
    void rotateRefreshToken_detectsReuseAndRevokesFamily() {
        String raw = "reused-token";
        RefreshToken revoked = new RefreshToken();
        revoked.setUserId("user-1");
        revoked.setFamilyId("fam-1");
        revoked.setTokenHash(TokenHashUtil.sha256Hex(raw));
        revoked.setExpiresAt(Instant.now().plus(1, ChronoUnit.DAYS));
        revoked.setRevoked(true);

        RefreshToken activeChild = new RefreshToken();
        activeChild.setUserId("user-1");
        activeChild.setFamilyId("fam-1");
        activeChild.setRevoked(false);

        when(refreshTokenRepository.findByTokenHash(TokenHashUtil.sha256Hex(raw)))
                .thenReturn(Optional.of(revoked));
        when(refreshTokenRepository.findByFamilyIdAndRevokedFalse("fam-1"))
                .thenReturn(List.of(activeChild));

        assertThatThrownBy(() -> refreshTokenService.rotateRefreshToken(raw))
                .isInstanceOf(UnauthorizedException.class);
        assertThat(activeChild.isRevoked()).isTrue();
        verify(refreshTokenRepository).saveAll(List.of(activeChild));
    }
}
