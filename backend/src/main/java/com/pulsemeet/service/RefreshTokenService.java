package com.pulsemeet.service;

import com.pulsemeet.exception.UnauthorizedException;
import com.pulsemeet.model.RefreshToken;
import com.pulsemeet.repository.RefreshTokenRepository;
import com.pulsemeet.security.TokenHashUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class RefreshTokenService {

    private static final Logger log = LoggerFactory.getLogger(RefreshTokenService.class);

    private final RefreshTokenRepository refreshTokenRepository;
    private final long refreshExpirationMs;

    public RefreshTokenService(
            RefreshTokenRepository refreshTokenRepository,
            @Value("${app.jwt.refresh-expiration-ms}") long refreshExpirationMs
    ) {
        this.refreshTokenRepository = refreshTokenRepository;
        this.refreshExpirationMs = refreshExpirationMs;
    }

    public String issueRefreshToken(String userId) {
        String familyId = UUID.randomUUID().toString();
        return createAndSaveToken(userId, familyId);
    }

    public RotationResult rotateRefreshToken(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new UnauthorizedException("INVALID_REFRESH_TOKEN", "Refresh token is missing");
        }

        String hash = TokenHashUtil.sha256Hex(rawRefreshToken);
        RefreshToken existing = refreshTokenRepository.findByTokenHash(hash)
                .orElseThrow(() -> new UnauthorizedException("INVALID_REFRESH_TOKEN", "Invalid refresh token"));

        if (existing.isRevoked()) {
            log.warn("Refresh token reuse detected for userId={} familyId={}", existing.getUserId(), existing.getFamilyId());
            revokeFamily(existing.getFamilyId());
            throw new UnauthorizedException("TOKEN_REUSE_DETECTED", "Refresh token reuse detected; session revoked");
        }

        if (existing.getExpiresAt().isBefore(Instant.now())) {
            existing.setRevoked(true);
            refreshTokenRepository.save(existing);
            throw new UnauthorizedException("REFRESH_TOKEN_EXPIRED", "Refresh token has expired");
        }

        String newRawToken = TokenHashUtil.generateOpaqueToken(48);
        String newHash = TokenHashUtil.sha256Hex(newRawToken);

        existing.setRevoked(true);
        existing.setReplacedByTokenHash(newHash);
        refreshTokenRepository.save(existing);

        RefreshToken replacement = new RefreshToken();
        replacement.setTokenHash(newHash);
        replacement.setUserId(existing.getUserId());
        replacement.setFamilyId(existing.getFamilyId());
        replacement.setExpiresAt(Instant.now().plusMillis(refreshExpirationMs));
        replacement.setRevoked(false);
        refreshTokenRepository.save(replacement);

        return new RotationResult(existing.getUserId(), newRawToken);
    }

    public void revokeByRawToken(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            return;
        }
        String hash = TokenHashUtil.sha256Hex(rawRefreshToken);
        refreshTokenRepository.findByTokenHash(hash)
                .ifPresent(token -> revokeFamily(token.getFamilyId()));
    }

    public void revokeAllForUser(String userId) {
        List<RefreshToken> active = refreshTokenRepository.findByUserIdAndRevokedFalse(userId);
        if (active.isEmpty()) {
            return;
        }
        active.forEach(t -> t.setRevoked(true));
        refreshTokenRepository.saveAll(active);
    }

    private String createAndSaveToken(String userId, String familyId) {
        String rawToken = TokenHashUtil.generateOpaqueToken(48);
        RefreshToken token = new RefreshToken();
        token.setTokenHash(TokenHashUtil.sha256Hex(rawToken));
        token.setUserId(userId);
        token.setFamilyId(familyId);
        token.setExpiresAt(Instant.now().plusMillis(refreshExpirationMs));
        token.setRevoked(false);
        refreshTokenRepository.save(token);
        return rawToken;
    }

    private void revokeFamily(String familyId) {
        List<RefreshToken> familyTokens = refreshTokenRepository.findByFamilyIdAndRevokedFalse(familyId);
        if (familyTokens.isEmpty()) {
            return;
        }
        familyTokens.forEach(t -> t.setRevoked(true));
        refreshTokenRepository.saveAll(familyTokens);
    }

    public record RotationResult(String userId, String newRefreshToken) {}
}
