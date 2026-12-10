package com.pulsemeet.dto.chat;

import jakarta.validation.constraints.NotBlank;

public record MarkReadRequest(
        @NotBlank(message = "Last read message ID is required")
        String lastReadMessageId
) {}
