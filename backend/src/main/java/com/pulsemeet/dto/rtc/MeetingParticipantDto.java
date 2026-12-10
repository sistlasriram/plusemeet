package com.pulsemeet.dto.rtc;

import com.pulsemeet.model.ParticipantState;

import java.time.Instant;

public record MeetingParticipantDto(
        String userId,
        String name,
        String avatarUrl,
        ParticipantState state,
        boolean muted,
        boolean videoOff,
        boolean handRaised,
        Instant joinedAt
) {}
