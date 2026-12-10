package com.pulsemeet.dto.chat;

import com.pulsemeet.model.PresenceStatus;

public record PresenceHeartbeatPayload(
        PresenceStatus status
) {}
