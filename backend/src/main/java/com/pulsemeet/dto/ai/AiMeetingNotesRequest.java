package com.pulsemeet.dto.ai;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AiMeetingNotesRequest(
        @NotBlank(message = "Meeting code is required")
        String meetingCode,

        @NotBlank(message = "Transcript is required")
        @Size(max = 20000, message = "Transcript too long")
        String transcript
) {}
