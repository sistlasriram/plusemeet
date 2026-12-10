package com.pulsemeet.service;

import com.pulsemeet.dto.rtc.IceServerDto;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;

@Service
public class IceServerService {

    private final List<String> stunUrls;
    private final List<String> turnUrls;
    private final String turnSecret;
    private final long turnTtlSeconds;

    public IceServerService(
            @Value("${app.rtc.stun-urls:stun:stun.l.google.com:19302}") String stunUrlsCsv,
            @Value("${app.rtc.turn-urls:}") String turnUrlsCsv,
            @Value("${app.rtc.turn-secret:}") String turnSecret,
            @Value("${app.rtc.turn-ttl-seconds:3600}") long turnTtlSeconds
    ) {
        this.stunUrls = parseCsv(stunUrlsCsv);
        this.turnUrls = parseCsv(turnUrlsCsv);
        this.turnSecret = turnSecret;
        this.turnTtlSeconds = turnTtlSeconds;
    }

    public List<IceServerDto> getIceServersForUser(String userId) {
        List<IceServerDto> servers = new ArrayList<>();
        if (!stunUrls.isEmpty()) {
            servers.add(new IceServerDto(stunUrls, null, null));
        }
        if (!turnUrls.isEmpty() && turnSecret != null && !turnSecret.isBlank()) {
            long expiry = Instant.now().getEpochSecond() + turnTtlSeconds;
            String username = expiry + ":" + userId;
            String credential = hmacSha1Base64(username, turnSecret);
            servers.add(new IceServerDto(turnUrls, username, credential));
        }
        return servers;
    }

    private List<String> parseCsv(String csv) {
        if (csv == null || csv.isBlank()) {
            return List.of();
        }
        return Arrays.stream(csv.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }

    private String hmacSha1Base64(String data, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA1"));
            byte[] raw = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(raw);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to generate TURN credential", e);
        }
    }
}
