package com.pulsemeet.dto.chat;

import jakarta.validation.constraints.NotBlank;

public record CreateDirectChatRequest(
        @NotBlank(message = "Recipient user ID is required")
        String recipientId
) {}
