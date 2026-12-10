package com.pulsemeet.dto.rtc;

import com.pulsemeet.model.ParticipantState;

import java.util.List;

public record MeetingJoinResponse(
        MeetingDto meeting,
        ParticipantState participantState,
        String sfuMode,
        String livekitUrl,
        String livekitToken,
        List<IceServerDto> iceServers
) {}
