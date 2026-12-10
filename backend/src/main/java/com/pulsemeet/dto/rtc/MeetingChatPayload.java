package com.pulsemeet.dto.rtc;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record MeetingChatPayload(
        @NotBlank(message = "Meeting code is required")
        String meetingCode,

        @NotBlank(message = "Message content is required")
        @Size(max = 1000, message = "Message too long")
        String content
) {}
