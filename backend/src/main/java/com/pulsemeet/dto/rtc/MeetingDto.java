package com.pulsemeet.dto.rtc;

import com.pulsemeet.model.MeetingStatus;

import java.time.Instant;
import java.util.List;

public record MeetingDto(
        String id,
        String code,
        String title,
        String hostId,
        Instant scheduledAt,
        MeetingStatus status,
        boolean waitingRoom,
        boolean locked,
        String recordingUrl,
        boolean allowChat,
        boolean allowScreenShare,
        boolean muteOnJoin,
        List<MeetingParticipantDto> participants,
        List<String> invitedEmails,
        Instant createdAt
) {}
