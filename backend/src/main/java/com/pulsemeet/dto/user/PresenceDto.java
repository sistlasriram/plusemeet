package com.pulsemeet.dto.user;

import com.pulsemeet.model.PresenceStatus;

import java.time.Instant;

public record PresenceDto(
        String userId,
        PresenceStatus status,
        Instant lastSeen
) {}
