package com.pulsemeet.service;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class LiveKitTokenServiceTest {

    @Test
    void generateJoinToken_issuesValidLiveKitJwtWithRoomGrant() {
        String secret = "devsecret_must_be_at_least_32_characters_long_12345";
        LiveKitTokenService service = new LiveKitTokenService("ws://localhost:7880", "devkey", secret);

        assertThat(service.isConfigured()).isTrue();
        String jwt = service.generateJoinToken("abc-defg-hij", "u1", "Alice", true);
        assertThat(jwt).isNotBlank();

        Claims claims = Jwts.parser()
                .verifyWith(Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8)))
                .build()
                .parseSignedClaims(jwt)
                .getPayload();

        assertThat(claims.getIssuer()).isEqualTo("devkey");
        assertThat(claims.getSubject()).isEqualTo("u1");
        assertThat(claims.get("name")).isEqualTo("Alice");
        @SuppressWarnings("unchecked")
        Map<String, Object> video = (Map<String, Object>) claims.get("video");
        assertThat(video).containsEntry("room", "abc-defg-hij");
        assertThat(video).containsEntry("roomAdmin", true);
    }
}
