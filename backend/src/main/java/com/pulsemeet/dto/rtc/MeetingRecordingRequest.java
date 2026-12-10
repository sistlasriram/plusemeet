package com.pulsemeet.dto.rtc;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record MeetingRecordingRequest(
        @NotBlank(message = "Recording URL is required")
        @Size(max = 1000, message = "Recording URL too long")
        String recordingUrl
) {}
