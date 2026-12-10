package com.pulsemeet.dto.rtc;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

public record CreateMeetingRequest(
        @NotBlank(message = "Meeting title is required")
        @Size(min = 2, max = 120, message = "Title must be between 2 and 120 characters")
        String title,

        Instant scheduledAt,

        boolean waitingRoom,

        boolean muteOnJoin,

        @Size(max = 50, message = "Too many invited emails")
        List<String> invitedEmails
) {}
