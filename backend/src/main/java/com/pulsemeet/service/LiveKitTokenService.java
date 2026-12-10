package com.pulsemeet.service;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Map;
import java.util.UUID;

@Service
public class LiveKitTokenService {

    private final String livekitUrl;
    private final String apiKey;
    private final SecretKey signingKey;

    public LiveKitTokenService(
            @Value("${app.rtc.livekit-url:}") String livekitUrl,
            @Value("${app.rtc.livekit-api-key:}") String apiKey,
            @Value("${app.rtc.livekit-api-secret:}") String apiSecret
    ) {
        this.livekitUrl = livekitUrl != null ? livekitUrl.trim() : "";
        this.apiKey = apiKey != null ? apiKey.trim() : "";
        if (apiSecret != null && apiSecret.getBytes(StandardCharsets.UTF_8).length >= 32) {
            this.signingKey = Keys.hmacShaKeyFor(apiSecret.getBytes(StandardCharsets.UTF_8));
        } else {
            this.signingKey = null;
        }
    }

    public boolean isConfigured() {
        return !livekitUrl.isBlank() && !apiKey.isBlank() && signingKey != null;
    }

    public String getLivekitUrl() {
        return livekitUrl;
    }

    public String generateJoinToken(String meetingCode, String userId, String userName, boolean isHost) {
        if (!isConfigured()) {
            return null;
        }
        Date now = new Date();
        Date exp = new Date(now.getTime() + 6 * 3600_000L);

        Map<String, Object> videoGrant = Map.of(
                "roomJoin", true,
                "room", meetingCode,
                "canPublish", true,
                "canSubscribe", true,
                "canPublishData", true,
                "roomAdmin", isHost
        );

        return Jwts.builder()
                .issuer(apiKey)
                .subject(userId)
                .id(UUID.randomUUID().toString())
                .notBefore(now)
                .issuedAt(now)
                .expiration(exp)
                .claim("name", userName)
                .claim("video", videoGrant)
                .signWith(signingKey)
                .compact();
    }
}
