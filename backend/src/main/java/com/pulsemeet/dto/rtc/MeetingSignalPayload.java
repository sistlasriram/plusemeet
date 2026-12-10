package com.pulsemeet.dto.rtc;

import jakarta.validation.constraints.NotBlank;

import java.util.Map;

public record MeetingSignalPayload(
        @NotBlank(message = "Meeting code is required")
        String meetingCode,

        @NotBlank(message = "Target user ID is required")
        String targetUserId,

        @NotBlank(message = "Signal type is required")
        String signalType,

        Map<String, Object> data
) {}
